package com.caelis.app.llm

import android.content.Context
import com.caelis.app.data.LocalModelSettings
import com.caelis.app.data.Role
import com.caelis.app.llama.LlamaBridge
import com.caelis.app.llama.TokenCallback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

sealed interface LocalState {
    data object Empty : LocalState
    data object Loading : LocalState
    data class Ready(val path: String, val info: String) : LocalState
    data class Failed(val error: String) : LocalState
}

object LocalModel {
    private val lock = Mutex()
    private val _state = MutableStateFlow<LocalState>(LocalState.Empty)
    val state: StateFlow<LocalState> = _state

    fun modelsDir(ctx: Context): File = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "models").apply { mkdirs() }

    fun listModels(ctx: Context): List<File> =
        (modelsDir(ctx).listFiles().orEmpty().toList() + File(ctx.filesDir, "models").listFiles().orEmpty())
            .filter { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) }
            .distinctBy { it.absolutePath }
            .sortedBy { it.name.lowercase() }

    suspend fun load(ctx: Context, s: LocalModelSettings): LocalState = withContext(Dispatchers.Default) {
        lock.withLock {
            if (s.path.isBlank() || !File(s.path).exists()) {
                return@withLock LocalState.Failed("Model file not found").also { _state.value = it }
            }
            (_state.value as? LocalState.Ready)?.let { if (it.path == s.path) return@withLock it }
            _state.value = LocalState.Loading
            LlamaBridge.init(ctx)
            val err = LlamaBridge.nativeLoad(s.path, s.contextSize, s.threads)
            val st = if (err.isEmpty()) LocalState.Ready(s.path, LlamaBridge.nativeInfo()) else LocalState.Failed(err)
            _state.value = st
            st
        }
    }

    suspend fun unload() = withContext(Dispatchers.Default) {
        lock.withLock { runCatching { LlamaBridge.nativeUnload() }; _state.value = LocalState.Empty }
    }
}

class LocalProvider(
    private val ctx: Context,
    private val settings: LocalModelSettings,
) : LlmProvider {
    override val displayName: String = "On-device · " + File(settings.path).nameWithoutExtension.ifBlank { "no model" }

    override fun stream(system: String, turns: List<ChatTurn>, params: GenParams): Flow<String> = callbackFlow {
        val st = LocalModel.load(ctx, settings)
        if (st !is LocalState.Ready) { close(ProviderException((st as? LocalState.Failed)?.error ?: "Model not ready")); return@callbackFlow }

        var history = normalize(turns)
        var result: String
        do {
            val roles = arrayOf("system") + history.map { if (it.role == Role.USER) "user" else "assistant" }
            val contents = arrayOf(system) + history.map { it.text }
            result = LlamaBridge.nativeGenerate(roles, contents, settings.maxTokens, settings.temperature,
                TokenCallback { bytes -> trySend(String(bytes, Charsets.UTF_8)).isSuccess })

            if (result == "PROMPT_TOO_LONG" && history.size > 1) history = history.drop(2).dropWhile { it.role != Role.USER }
            else break
        } while (history.isNotEmpty())
        if (result.isEmpty()) close() else close(ProviderException(if (result == "PROMPT_TOO_LONG") "Message too long for the context window" else result))
        awaitClose { LlamaBridge.nativeStop() }
    }.buffer(Channel.UNLIMITED).flowOn(Dispatchers.Default)
}

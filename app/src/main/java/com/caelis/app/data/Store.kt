package com.caelis.app.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

class Store private constructor(private val dir: File) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()

    private val _settings = MutableStateFlow(read("settings.json", Settings.serializer()) ?: Settings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private val _channels = MutableStateFlow(
        read("channels.json", ListSerializer(Channel.serializer())) ?: listOf(Channel(id = Channel.MAIN, name = "Caelis"))
    )
    val channels: StateFlow<List<Channel>> = _channels.asStateFlow()

    private val _messages = MutableStateFlow(read("messages.json", ListSerializer(Message.serializer())) ?: emptyList())
    val messages: StateFlow<List<Message>> = _messages.asStateFlow()

    private val _tasks = MutableStateFlow(read("tasks.json", ListSerializer(TaskItem.serializer())) ?: emptyList())
    val tasks: StateFlow<List<TaskItem>> = _tasks.asStateFlow()

    private val _memory = MutableStateFlow(read("memory.json", ListSerializer(MemoryItem.serializer())) ?: emptyList())
    val memory: StateFlow<List<MemoryItem>> = _memory.asStateFlow()

    fun updateSettings(f: (Settings) -> Settings) { _settings.update(f); persist("settings.json", Settings.serializer(), _settings.value) }

    fun addChannel(name: String): Channel {
        val c = Channel(name = name.trim().ifEmpty { "New channel" })
        _channels.update { it + c }; saveChannels(); return c
    }
    fun deleteChannel(id: String) {
        if (id == Channel.MAIN) return
        _channels.update { l -> l.filterNot { it.id == id } }
        _messages.update { l -> l.filterNot { it.channelId == id } }
        saveChannels(); saveMessages()
    }

    fun addMessage(m: Message) { _messages.update { it + m }; saveMessages() }
    fun updateMessage(id: String, text: String, persistNow: Boolean = true) {
        _messages.update { l -> l.map { if (it.id == id) it.copy(text = text) else it } }
        if (persistNow) saveMessages()
    }
    fun replaceMessage(m: Message) { _messages.update { l -> l.map { if (it.id == m.id) m else it } }; saveMessages() }
    fun clearChannel(id: String) { _messages.update { l -> l.filterNot { it.channelId == id } }; saveMessages() }
    fun messagesFor(channelId: String) = _messages.value.filter { it.channelId == channelId }

    fun upsertTask(t: TaskItem) {
        _tasks.update { l -> if (l.any { it.id == t.id }) l.map { if (it.id == t.id) t else it } else l + t }
        persist("tasks.json", ListSerializer(TaskItem.serializer()), _tasks.value)
    }
    fun deleteTask(id: String) {
        _tasks.update { l -> l.filterNot { it.id == id } }
        persist("tasks.json", ListSerializer(TaskItem.serializer()), _tasks.value)
    }

    fun remember(text: String) {
        val t = text.trim(); if (t.isEmpty()) return
        if (_memory.value.any { it.text.equals(t, ignoreCase = true) }) return
        _memory.update { it + MemoryItem(text = t) }
        persist("memory.json", ListSerializer(MemoryItem.serializer()), _memory.value)
    }
    fun forget(id: String) {
        _memory.update { l -> l.filterNot { it.id == id } }
        persist("memory.json", ListSerializer(MemoryItem.serializer()), _memory.value)
    }
    fun forgetAll() { _memory.value = emptyList(); persist("memory.json", ListSerializer(MemoryItem.serializer()), emptyList()) }

    private fun saveChannels() = persist("channels.json", ListSerializer(Channel.serializer()), _channels.value)
    private fun saveMessages() = persist("messages.json", ListSerializer(Message.serializer()), _messages.value)

    private fun <T> read(name: String, s: KSerializer<T>): T? = try {
        File(dir, name).takeIf { it.exists() }?.readText()?.let { json.decodeFromString(s, it) }
    } catch (e: Exception) { null }

    private fun <T> persist(name: String, s: KSerializer<T>, value: T) {
        io.launch {
            writeLock.withLock {
                val tmp = File(dir, "$name.tmp")
                tmp.writeText(json.encodeToString(s, value))
                tmp.renameTo(File(dir, name))
            }
        }
    }

    companion object {
        @Volatile private var instance: Store? = null
        fun get(ctx: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(File(ctx.filesDir, "store").apply { mkdirs() }).also { instance = it }
        }
    }
}

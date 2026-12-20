package com.caelis.app.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.caelis.app.agent.Agent
import com.caelis.app.agent.Scheduler
import com.caelis.app.data.Channel
import com.caelis.app.data.ProviderConfig
import com.caelis.app.data.Settings
import com.caelis.app.data.TaskItem
import com.caelis.app.llm.LocalModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val agent = Agent.get(app)
    val store = agent.store
    val providers = agent.providers

    val settings = store.settings
    val channels = store.channels
    val messages = store.messages
    val tasks = store.tasks
    val memory = store.memory
    val busy = agent.busy
    val localState = LocalModel.state

    private val _currentChannel = MutableStateFlow(Channel.MAIN)
    val currentChannel = _currentChannel.asStateFlow()

    private val _importProgress = MutableStateFlow<Float?>(null)
    val importProgress = _importProgress.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast = _toast.asStateFlow()
    fun toast(msg: String?) { _toast.value = msg }

    fun selectChannel(id: String) { _currentChannel.value = id }
    fun newChannel(name: String) { selectChannel(store.addChannel(name).id) }
    fun deleteChannel(id: String) { store.deleteChannel(id); if (_currentChannel.value == id) selectChannel(Channel.MAIN) }

    fun send(text: String) = agent.send(_currentChannel.value, text)
    fun stop() = agent.stop(_currentChannel.value)
    fun retry() = agent.respond(_currentChannel.value)
    fun briefNow() = Scheduler.briefNow(getApplication())

    fun updateSettings(f: (Settings) -> Settings) {
        val before = settings.value
        store.updateSettings(f)
        val after = settings.value
        if (before.briefEnabled != after.briefEnabled || before.briefHour != after.briefHour || before.briefMinute != after.briefMinute ||
            before.checkInsEnabled != after.checkInsEnabled) Scheduler.scheduleAll(getApplication())
    }

    fun isAvailable(c: ProviderConfig) = providers.isAvailable(c, settings.value)
    fun hasKey(id: String) = providers.vault.has(id)
    fun setActive(id: String) = updateSettings { it.copy(activeProviderId = id) }
    fun saveProvider(c: ProviderConfig, apiKey: String?) {
        if (apiKey != null) providers.vault.put(c.id, apiKey)
        updateSettings { s -> s.copy(providers = if (s.providers.any { it.id == c.id }) s.providers.map { if (it.id == c.id) c else it } else s.providers + c) }
    }
    fun removeProvider(id: String) {
        providers.vault.put(id, "")
        updateSettings { s -> s.copy(providers = s.providers.filterNot { it.id == id }) }
    }
    suspend fun fetchModels(c: ProviderConfig, apiKey: String?): Result<List<String>> = runCatching {
        if (!apiKey.isNullOrBlank()) providers.vault.put(c.id, apiKey)
        providers.build(c, settings.value).listModels()
    }

    fun localModels(): List<File> = LocalModel.listModels(getApplication())
    fun modelsDir(): File = LocalModel.modelsDir(getApplication())

    fun selectLocalModel(path: String) {
        updateSettings { it.copy(local = it.local.copy(path = path)) }
        loadLocal()
    }

    fun loadLocal() = viewModelScope.launch {
        LocalModel.unload()
        LocalModel.load(getApplication(), settings.value.local)
    }

    fun unloadLocal() = viewModelScope.launch { LocalModel.unload() }

    fun deleteLocalModel(f: File) = viewModelScope.launch {
        if (settings.value.local.path == f.absolutePath) { LocalModel.unload(); updateSettings { it.copy(local = it.local.copy(path = "")) } }
        withContext(Dispatchers.IO) { f.delete() }
    }

    fun importGguf(uri: Uri) = viewModelScope.launch {
        val ctx = getApplication<Application>()
        val (name, size) = withContext(Dispatchers.IO) {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                c.moveToFirst()
                val n = c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
                val s = c.getColumnIndex(OpenableColumns.SIZE).let { if (it >= 0) c.getLong(it) else -1L }
                n to s
            } ?: ("model.gguf" to -1L)
        }
        if (!name.endsWith(".gguf", true)) { toast("That isn't a .gguf file"); return@launch }
        val dest = File(modelsDir(), name)
        _importProgress.value = 0f
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                ctx.contentResolver.openInputStream(uri)!!.use { input ->
                    File(dest.path + ".part").outputStream().use { out ->
                        val buf = ByteArray(1 shl 20); var copied = 0L
                        while (true) {
                            val r = input.read(buf); if (r < 0) break
                            out.write(buf, 0, r); copied += r
                            if (size > 0) _importProgress.value = copied.toFloat() / size
                        }
                    }
                }
                File(dest.path + ".part").renameTo(dest)
            }.getOrElse { File(dest.path + ".part").delete(); false }
        }
        _importProgress.value = null
        if (ok) { toast("Imported ${dest.name}"); selectLocalModel(dest.absolutePath) } else toast("Import failed")
    }

    fun addTask(title: String, due: Long? = null, status: com.caelis.app.data.TaskStatus = com.caelis.app.data.TaskStatus.ACTIVE) {
        if (title.isNotBlank()) store.upsertTask(TaskItem(title = title.trim(), due = due, status = status))
    }
    fun updateTask(t: TaskItem) = store.upsertTask(t)
    fun deleteTask(id: String) = store.deleteTask(id)
    fun remember(text: String) = store.remember(text)
    fun forget(id: String) = store.forget(id)
    fun forgetAll() = store.forgetAll()
}

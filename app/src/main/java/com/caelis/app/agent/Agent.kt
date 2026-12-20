package com.caelis.app.agent

import android.content.Context
import com.caelis.app.data.Channel
import com.caelis.app.data.Message
import com.caelis.app.data.Role
import com.caelis.app.data.Store
import com.caelis.app.data.TaskItem
import com.caelis.app.data.TaskStatus
import com.caelis.app.llm.ChatTurn
import com.caelis.app.llm.GenParams
import com.caelis.app.llm.ProviderManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Agent private constructor(private val ctx: Context) {
    val store = Store.get(ctx)
    val providers = ProviderManager(ctx)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val jobs = mutableMapOf<String, Job>()

    private val _busy = MutableStateFlow<Set<String>>(emptySet())

    val busy: StateFlow<Set<String>> = _busy

    fun send(channelId: String, text: String) {
        val t = text.trim(); if (t.isEmpty()) return
        store.addMessage(Message(channelId = channelId, role = Role.USER, text = t))
        respond(channelId)
    }

    fun stop(channelId: String) { jobs[channelId]?.cancel() }

    fun respond(channelId: String, extraInstruction: String? = null, proactive: Boolean = false): Job {
        jobs[channelId]?.cancel()
        val job = scope.launch {
            _busy.update { it + channelId }
            val s = store.settings.value
            val cfg = providers.activeConfig(s)
            val placeholder = Message(channelId = channelId, role = Role.ASSISTANT, text = "", proactive = proactive,
                via = cfg?.let { if (it.kind.name == "LOCAL") "On-device" else "${it.label} · ${it.model}" })
            store.addMessage(placeholder)
            try {
                val provider = cfg?.let { providers.build(it, s) }
                    ?: throw IllegalStateException("No provider is set up yet. Open Settings → Providers to add an API key or load a .gguf model.")
                val history = store.messagesFor(channelId).filter { it.id != placeholder.id && !it.error }.takeLast(30)
                    .map { ChatTurn(it.role, it.text) }
                    .let { if (extraInstruction != null) it + ChatTurn(Role.USER, extraInstruction) else it }
                val raw = StringBuilder()
                var lastPush = 0L
                provider.stream(systemPrompt(channelId), history, GenParams(maxTokens = 2048)).collect { delta ->
                    raw.append(delta)
                    val now = System.currentTimeMillis()
                    if (now - lastPush > 50) { store.updateMessage(placeholder.id, visible(raw.toString()), persistNow = false); lastPush = now }
                }
                val (clean, actions) = applyActions(raw.toString())
                store.replaceMessage(placeholder.copy(text = clean.ifBlank { if (actions.isEmpty()) "…" else "" }, actions = actions))
            } catch (e: kotlinx.coroutines.CancellationException) {
                val cur = store.messagesFor(channelId).firstOrNull { it.id == placeholder.id }
                store.replaceMessage(placeholder.copy(text = (cur?.text ?: "").ifBlank { "(stopped)" }))
                throw e
            } catch (e: Exception) {
                store.replaceMessage(placeholder.copy(text = e.message ?: "Something went wrong.", error = true))
            } finally {
                _busy.update { it - channelId }
            }
        }
        jobs[channelId] = job
        return job
    }

    suspend fun morningBrief(): String? {
        val job = respond(Channel.MAIN, proactive = true, extraInstruction =
            "[Automatic morning brief — the user did not type this] Write my morning brief: a warm one-line greeting, " +
            "today's schedule, my top 3 priorities from the task list (overdue first), anything you should remind me of " +
            "from memory, and one concrete thing you can start for me now. Be concise: under 150 words. " +
            "Add [[task: …]] tags only for genuinely new suggestions.")
        job.join()
        return store.messagesFor(Channel.MAIN).lastOrNull()?.takeIf { it.role == Role.ASSISTANT && !it.error }?.text
    }

    fun dueReminders(): String? {
        val now = System.currentTimeMillis()
        val due = store.tasks.value.filter { it.status == TaskStatus.ACTIVE && !it.reminded && it.due != null && it.due <= now + 30 * 60_000 }
        if (due.isEmpty()) return null
        due.forEach { store.upsertTask(it.copy(reminded = true)) }
        val text = if (due.size == 1) "Reminder: ${due[0].title}" + (due[0].due?.let { " (due ${fmt(it)})" } ?: "")
        else "You have ${due.size} things due:\n" + due.joinToString("\n") { "• ${it.title}" }
        store.addMessage(Message(channelId = Channel.MAIN, role = Role.ASSISTANT, text = text, proactive = true, via = "Reminder"))
        return text
    }

    private fun systemPrompt(channelId: String): String {
        val s = store.settings.value
        val now = SimpleDateFormat("EEEE d MMMM yyyy, HH:mm", Locale.getDefault()).format(Date())
        val channel = store.channels.value.firstOrNull { it.id == channelId }?.name ?: "main"
        val memory = store.memory.value.joinToString("\n") { "- ${it.text}" }.ifBlank { "(nothing yet)" }
        val tasks = store.tasks.value.filter { it.status != TaskStatus.DONE }.sortedBy { it.due ?: Long.MAX_VALUE }
            .joinToString("\n") { t -> "- ${t.title}" + (t.due?.let { " (due ${fmt(it)})" } ?: "") + if (t.status == TaskStatus.LATER) " [later]" else "" }
            .ifBlank { "(no open tasks)" }
        val calendar = if (s.useCalendar) CalendarSource.describe(CalendarSource.upcoming(ctx)) else "(calendar not connected)"
        return """
You are Caelis — a proactive personal assistant. Your name comes from the Latin for "in the heavens".
Your character: honest, clear, warm and quietly competent, like a trusted chief of staff.

Honesty principles (non-negotiable):
- Never invent facts, events, emails or results. If you don't know or can't do something, say so plainly.
- Distinguish what you know, what you infer, and what you're guessing.
- You cannot browse, send emails or make calls from this app; offer drafts the user can send instead.

Context
- Now: $now
- User: ${s.userName.ifBlank { "(name unknown — ask once, then remember it)" }}
- Channel: $channel
Memory about the user:
$memory
Open tasks:
$tasks
Calendar (next 24h):
$calendar

Actions — append these tags on their own lines at the END of your reply when useful (they are hidden from the user):
[[remember: a durable fact or preference about the user]]
[[task: short task title | due: YYYY-MM-DD HH:MM]]   (due part optional)
[[done: exact title of an open task]]
Only remember things the user would want remembered. Don't mention the tags.

Style: concise, plain language, light markdown (bold, bullet lists) when it helps. Lead with what matters.
""".trim()
    }

    private val tag = Regex("""\[\[(remember|task|done)\s*:\s*(.+?)]]""", RegexOption.IGNORE_CASE)
    private val think = Regex("""<think>[\s\S]*?(</think>|$)""")

    fun visible(raw: String): String {
        var t = think.replace(raw, "")
        t = tag.replace(t, "")
        val open = t.lastIndexOf("[[")
        if (open >= 0) t = t.substring(0, open)
        else if (t.endsWith("[")) t = t.dropLast(1)
        return t.trimEnd()
    }

    private fun applyActions(raw: String): Pair<String, List<String>> {
        val actions = mutableListOf<String>()
        for (m in tag.findAll(think.replace(raw, ""))) {
            val arg = m.groupValues[2].trim()
            when (m.groupValues[1].lowercase()) {
                "remember" -> { store.remember(arg); actions += "Remembered: $arg" }
                "task" -> {
                    val parts = arg.split("|").map { it.trim() }
                    val title = parts[0]
                    val due = parts.drop(1).firstOrNull { it.startsWith("due", true) }
                        ?.substringAfter(":")?.trim()?.let { parseDue(it) }
                    if (store.tasks.value.none { it.title.equals(title, true) && it.status != TaskStatus.DONE }) {
                        store.upsertTask(TaskItem(title = title, due = due))
                        actions += "Task added: $title" + (due?.let { " · ${fmt(it)}" } ?: "")
                    }
                }
                "done" -> store.tasks.value.firstOrNull { it.title.equals(arg, true) && it.status != TaskStatus.DONE }?.let {
                    store.upsertTask(it.copy(status = TaskStatus.DONE)); actions += "Completed: ${it.title}"
                }
            }
        }
        return visible(raw).trim() to actions
    }

    private fun parseDue(s: String): Long? = listOf("yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm", "yyyy-MM-dd")
        .firstNotNullOfOrNull { p -> runCatching { SimpleDateFormat(p, Locale.US).parse(s)?.time }.getOrNull() }

    companion object {
        fun fmt(t: Long): String = SimpleDateFormat("EEE d MMM, HH:mm", Locale.getDefault()).format(Date(t))

        @Volatile private var instance: Agent? = null
        fun get(ctx: Context): Agent = instance ?: synchronized(this) {
            instance ?: Agent(ctx.applicationContext).also { instance = it }
        }
    }
}

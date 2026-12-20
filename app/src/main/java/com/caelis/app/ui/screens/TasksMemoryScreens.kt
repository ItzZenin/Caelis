package com.caelis.app.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.caelis.app.agent.Agent
import com.caelis.app.data.MemoryItem
import com.caelis.app.data.TaskItem
import com.caelis.app.data.TaskStatus
import com.caelis.app.ui.AppViewModel
import com.caelis.app.ui.components.CaelisIcons
import com.caelis.app.ui.components.CaelisLogo
import java.util.Calendar

@Composable
fun ScreenHeader(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun EmptyHint(text: String) {
    Column(Modifier.fillMaxWidth().padding(top = 60.dp, start = 32.dp, end = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CaelisLogo(72.dp, alive = false)
        Spacer(Modifier.height(14.dp))
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun TasksScreen(vm: AppViewModel) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    var draft by rememberSaveable { mutableStateOf("") }
    var due by remember { mutableStateOf<Long?>(null) }
    val ctx = LocalContext.current
    val status = listOf(TaskStatus.ACTIVE, TaskStatus.LATER, TaskStatus.DONE)[tab]
    val shown = tasks.filter { it.status == status }.sortedWith(compareBy<TaskItem> { it.due ?: Long.MAX_VALUE }.thenByDescending { it.created })

    fun pickDue() {
        val c = Calendar.getInstance()
        DatePickerDialog(ctx, { _, y, mo, d ->
            TimePickerDialog(ctx, { _, h, mi ->
                due = Calendar.getInstance().apply { set(y, mo, d, h, mi, 0) }.timeInMillis
            }, 9, 0, true).show()
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Tasks", "A to-do list you share with Caelis")
        SecondaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
            listOf("Active", "Later", "Done").forEachIndexed { i, l ->
                val n = tasks.count { it.status == listOf(TaskStatus.ACTIVE, TaskStatus.LATER, TaskStatus.DONE)[i] }
                Tab(tab == i, onClick = { tab = i }, text = { Text(if (n > 0) "$l · $n" else l) })
            }
        }
        if (status != TaskStatus.DONE) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), placeholder = { Text("Add a task") }, singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    supportingText = due?.let { { Text("Due ${Agent.fmt(it)}") } })
                IconButton(onClick = ::pickDue) { Icon(CaelisIcons.Calendar, "Due date", tint = if (due != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
                IconButton(onClick = {
                    vm.addTask(draft, due, status)
                    draft = ""; due = null
                }, enabled = draft.isNotBlank()) { Icon(CaelisIcons.Plus, "Add") }
            }
        }
        if (shown.isEmpty()) EmptyHint(when (status) {
            TaskStatus.ACTIVE -> "Nothing active. Tell Caelis \"remind me to…\" or add a task above."
            TaskStatus.LATER -> "Things you've parked for later show up here."
            TaskStatus.DONE -> "Finished tasks land here. Each one is a small victory — a laurel leaf."
        })
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.id }) { t -> TaskRow(t, vm, Modifier.animateItem()) }
        }
    }
}

@Composable
private fun TaskRow(t: TaskItem, vm: AppViewModel, modifier: Modifier) {
    val done = t.status == TaskStatus.DONE
    val overdue = !done && t.due != null && t.due < System.currentTimeMillis()
    var menu by remember { mutableStateOf(false) }
    val checkScale by animateFloatAsState(if (done) 1f else 0.85f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "chk")
    val checkBg by animateColorAsState(if (done) MaterialTheme.colorScheme.primary else Color.Transparent, label = "chkbg")
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(26.dp).scale(checkScale).clip(CircleShape).background(checkBg)
                    .clickable { vm.updateTask(t.copy(status = if (done) TaskStatus.ACTIVE else TaskStatus.DONE)) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (done) CaelisIcons.Check else CaelisIcons.Circle, "Toggle", Modifier.size(if (done) 16.dp else 26.dp),
                    tint = if (done) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.outline)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t.title, style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                    color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                t.due?.let {
                    Text((if (overdue) "Overdue · " else "Due ") + Agent.fmt(it), style = MaterialTheme.typography.labelMedium,
                        color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Box {
                TextButton(onClick = { menu = true }) { Text("•••") }
                DropdownMenu(menu, { menu = false }) {
                    if (t.status != TaskStatus.LATER) DropdownMenuItem(text = { Text("Save for later") }, onClick = { vm.updateTask(t.copy(status = TaskStatus.LATER)); menu = false })
                    if (t.status != TaskStatus.ACTIVE) DropdownMenuItem(text = { Text("Make active") }, onClick = { vm.updateTask(t.copy(status = TaskStatus.ACTIVE)); menu = false })
                    DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(CaelisIcons.Trash, null) }, onClick = { vm.deleteTask(t.id); menu = false })
                }
            }
        }
    }
}

@Composable
fun MemoryScreen(vm: AppViewModel) {
    val memory by vm.memory.collectAsStateWithLifecycle()
    var draft by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Memory", "What Caelis knows about you. Nothing hidden — edit freely.")
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), placeholder = { Text("Teach Caelis something") },
                singleLine = true, shape = RoundedCornerShape(16.dp))
            IconButton(onClick = { vm.remember(draft); draft = "" }, enabled = draft.isNotBlank()) { Icon(CaelisIcons.Plus, "Add") }
        }
        if (memory.isEmpty()) EmptyHint("Caelis hasn't remembered anything yet. As you talk, she'll note preferences and facts here — and you can always see and delete them.")
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(memory.asReversed(), key = { it.id }) { m -> MemoryRow(m, onForget = { vm.forget(m.id) }, modifier = Modifier.animateItem()) }
        }
        if (memory.isNotEmpty()) {
            TextButton(onClick = { if (confirm) { vm.forgetAll(); confirm = false } else confirm = true },
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(8.dp)) {
                Text(if (confirm) "Tap again to forget everything" else "Forget everything", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun MemoryRow(m: MemoryItem, onForget: () -> Unit, modifier: Modifier) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(start = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(CaelisIcons.Brain, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text(m.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            IconButton(onClick = onForget) { Icon(CaelisIcons.X, "Forget", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

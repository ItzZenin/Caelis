package com.caelis.app.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.caelis.app.agent.CalendarSource
import com.caelis.app.data.ProviderConfig
import com.caelis.app.data.ProviderKind
import com.caelis.app.data.ProviderPresets
import com.caelis.app.data.newId
import com.caelis.app.llm.LocalState
import com.caelis.app.ui.AppViewModel
import com.caelis.app.ui.components.CaelisIcons
import com.caelis.app.ui.components.CaelisLogo
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Settings", "Providers, on-device model and proactive behaviour")
        Section("You") {
            var name by remember(s.userName) { mutableStateOf(s.userName) }
            OutlinedTextField(name, { name = it; vm.updateSettings { st -> st.copy(userName = it) } }, Modifier.fillMaxWidth(),
                label = { Text("Your name") }, singleLine = true, shape = RoundedCornerShape(14.dp))
        }
        ProvidersSection(vm)
        LocalModelSection(vm)
        ProactiveSection(vm)
        Section("About") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CaelisLogo(48.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Caelis 0.1", style = MaterialTheme.typography.titleMedium)
                    Text("Caelis — Latin for \"in the heavens\". Built to be honest about what she knows, what she did, and what she remembers.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("On-device inference by llama.cpp (MIT). Icons: Lucide (ISC), Tabler Icons (MIT).",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun Section(title: String, trailing: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title.uppercase(Locale.ROOT), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            trailing()
        }
        Spacer(Modifier.height(8.dp))
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
        }
    }
}

@Composable
private fun ProvidersSection(vm: AppViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    var addMenu by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf<String?>(null) }
    val active = vm.providers.activeConfig(s)
    Section("Providers", trailing = {
        androidx.compose.foundation.layout.Box {
            TextButton(onClick = { addMenu = true }) { Icon(CaelisIcons.Plus, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Add") }
            DropdownMenu(addMenu, { addMenu = false }) {
                ProviderPresets.all.forEach { p ->
                    DropdownMenuItem(text = { Text(p.label) }, onClick = {
                        val c = ProviderConfig(id = newId(), kind = p.kind, label = p.label, baseUrl = p.baseUrl, model = p.model)
                        vm.saveProvider(c, null); expanded = c.id; addMenu = false
                    })
                }
            }
        }
    }) {
        Text("Switch between any provider that's ready. Keys are encrypted with the Android Keystore and never leave your phone except to call that provider.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        s.providers.forEach { c ->
            ProviderRow(vm, c, isActive = c.id == active?.id, expanded = expanded == c.id,
                onToggle = { expanded = if (expanded == c.id) null else c.id })
        }
    }
}

@Composable
private fun ProviderRow(vm: AppViewModel, c: ProviderConfig, isActive: Boolean, expanded: Boolean, onToggle: () -> Unit) {
    val available = vm.isAvailable(c)
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, label = "chev")
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (isActive) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null) {
        Column {
            Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                RadioButton(isActive, onClick = { if (available) vm.setActive(c.id) else onToggle() }, enabled = true)
                Column(Modifier.weight(1f)) {
                    Text(c.label, fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            c.kind == ProviderKind.LOCAL -> if (available) File(vm.settings.value.local.path).name else "Pick a .gguf model below"
                            available -> c.model
                            else -> "Needs setup"
                        },
                        style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (available) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    )
                }
                Icon(if (c.kind == ProviderKind.LOCAL) CaelisIcons.Cpu else CaelisIcons.KeyRound, null, Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                if (c.kind != ProviderKind.LOCAL) Icon(CaelisIcons.ChevronDown, null, Modifier.padding(start = 6.dp).size(18.dp).rotate(chevron))
            }
            AnimatedVisibility(expanded && c.kind != ProviderKind.LOCAL, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                ProviderEditor(vm, c)
            }
        }
    }
}

@Composable
private fun ProviderEditor(vm: AppViewModel, c: ProviderConfig) {
    var label by remember(c.id) { mutableStateOf(c.label) }
    var baseUrl by remember(c.id) { mutableStateOf(c.baseUrl) }
    var model by remember(c.id) { mutableStateOf(c.model) }
    var key by remember(c.id) { mutableStateOf("") }
    var models by remember(c.id) { mutableStateOf<List<String>>(emptyList()) }
    var modelMenu by remember { mutableStateOf(false) }
    var fetching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val hasKey = vm.hasKey(c.id)
    fun current() = c.copy(label = label.trim(), baseUrl = baseUrl.trim(), model = model.trim())

    Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        OutlinedTextField(label, { label = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
        OutlinedTextField(baseUrl, { baseUrl = it }, Modifier.fillMaxWidth(), label = { Text("Base URL") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(if (hasKey) "API key (saved — type to replace)" else "API key") },
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        androidx.compose.foundation.layout.Box {
            OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth(), label = { Text("Model") }, singleLine = true,
                trailingIcon = {
                    IconButton(onClick = {
                        fetching = true
                        scope.launch {
                            vm.fetchModels(current(), key.ifBlank { null })
                                .onSuccess { models = it; modelMenu = it.isNotEmpty(); if (it.isEmpty()) vm.toast("No models returned") }
                                .onFailure { vm.toast("Couldn't list models: ${it.message}") }
                            fetching = false
                        }
                    }) { if (fetching) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(CaelisIcons.RefreshCw, "Fetch models") }
                })
            DropdownMenu(modelMenu, { modelMenu = false }, Modifier.heightIn(max = 360.dp)) {
                models.forEach { m -> DropdownMenuItem(text = { Text(m) }, onClick = { model = m; modelMenu = false }) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                vm.saveProvider(current(), key.ifBlank { null }); key = ""
                if (vm.isAvailable(current())) vm.setActive(c.id)
                vm.toast("Saved ${label.trim()}")
            }) { Text("Save & use") }
            OutlinedButton(onClick = { vm.removeProvider(c.id) }) { Text("Remove") }
        }
    }
}

@Composable
private fun LocalModelSection(vm: AppViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val state by vm.localState.collectAsStateWithLifecycle()
    val progress by vm.importProgress.collectAsStateWithLifecycle()
    var refresh by remember { mutableStateOf(0) }
    val files = remember(refresh, progress, s.local.path) { vm.localModels() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.importGguf(it) } }

    Section("On-device model (llama.cpp)") {
        Text("Run a .gguf model fully offline. Small instruct models (1–4B, Q4_K_M) work best on phones — e.g. Llama 3.2 3B, Qwen3 4B, Gemma 3 4B.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(verticalAlignment = Alignment.CenterVertically) {
            when (val st = state) {
                is LocalState.Loading -> { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)); Text("Loading model…") }
                is LocalState.Ready -> Text("● Loaded: ${st.info}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                is LocalState.Failed -> Text("Couldn't load: ${st.error}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                LocalState.Empty -> Text("Not loaded (loads automatically on first message)", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        files.forEach { f ->
            Row(Modifier.fillMaxWidth().clickable { vm.selectLocalModel(f.absolutePath) }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(s.local.path == f.absolutePath, onClick = { vm.selectLocalModel(f.absolutePath) })
                Column(Modifier.weight(1f)) {
                    Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(String.format(Locale.US, "%.2f GB", f.length() / 1e9), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { vm.deleteLocalModel(f); refresh++ }) { Icon(CaelisIcons.Trash, "Delete", Modifier.size(18.dp)) }
            }
        }
        progress?.let {
            Text("Importing… ${(it * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            LinearProgressIndicator(progress = { it }, Modifier.fillMaxWidth())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = progress == null) {
                Icon(CaelisIcons.FolderOpen, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Import .gguf")
            }
            if (state is LocalState.Ready) OutlinedButton(onClick = { vm.unloadLocal() }) { Text("Unload") }
            else if (s.local.path.isNotBlank()) OutlinedButton(onClick = { vm.loadLocal() }) { Text("Load now") }
            IconButton(onClick = { refresh++ }) { Icon(CaelisIcons.RefreshCw, "Rescan") }
        }
        Text("Tip: you can also copy models over USB into\n${vm.modelsDir().absolutePath}", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LabeledSlider("Context size", s.local.contextSize.toFloat(), 1024f..16384f, steps = 14, display = { "${it.toInt()} tokens" }) { v ->
            vm.updateSettings { it.copy(local = it.local.copy(contextSize = (v / 1024).toInt() * 1024)) }
        }
        LabeledSlider("Max reply length", s.local.maxTokens.toFloat(), 128f..4096f, steps = 30, display = { "${it.toInt()} tokens" }) { v ->
            vm.updateSettings { it.copy(local = it.local.copy(maxTokens = v.toInt())) }
        }
        LabeledSlider("Temperature", s.local.temperature, 0f..1.5f, steps = 14, display = { String.format(Locale.US, "%.1f", it) }) { v ->
            vm.updateSettings { it.copy(local = it.local.copy(temperature = v)) }
        }
        LabeledSlider("CPU threads", s.local.threads.toFloat(), 0f..12f, steps = 11, display = { if (it < 1f) "Auto" else "${it.toInt()}" }) { v ->
            vm.updateSettings { it.copy(local = it.local.copy(threads = v.toInt())) }
        }
        Text("Context size and threads apply the next time the model loads.", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, display: (Float) -> String, onChange: (Float) -> Unit) {
    var v by remember(value) { mutableStateOf(value) }
    Column {
        Row { Text(label, Modifier.weight(1f)); Text(display(v), color = MaterialTheme.colorScheme.primary) }
        Slider(v, { v = it }, valueRange = range, steps = steps, onValueChangeFinished = { onChange(v) })
    }
}

@Composable
private fun ProactiveSection(vm: AppViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val calPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.updateSettings { it.copy(useCalendar = granted) }
        if (!granted) vm.toast("Calendar permission denied")
    }
    Section("Proactive") {
        ToggleRow("Morning brief", "Priorities, schedule and a head start each morning", s.briefEnabled) { on -> vm.updateSettings { it.copy(briefEnabled = on) } }
        AnimatedVisibility(s.briefEnabled) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Brief time", Modifier.weight(1f))
                TextButton(onClick = {
                    TimePickerDialog(ctx, { _, h, m -> vm.updateSettings { it.copy(briefHour = h, briefMinute = m) } }, s.briefHour, s.briefMinute, true).show()
                }) { Text(String.format(Locale.US, "%02d:%02d", s.briefHour, s.briefMinute)) }
                TextButton(onClick = { vm.briefNow(); vm.toast("Preparing your brief…") }) { Text("Send now") }
            }
        }
        ToggleRow("Reminders", "Notify you when tasks are due", s.checkInsEnabled) { on -> vm.updateSettings { it.copy(checkInsEnabled = on) } }
        ToggleRow("Use my calendar", "Read today's events from this phone's calendar (read-only)", s.useCalendar && CalendarSource.hasPermission(ctx)) { on ->
            if (on && !CalendarSource.hasPermission(ctx)) calPerm.launch(Manifest.permission.READ_CALENDAR)
            else vm.updateSettings { it.copy(useCalendar = on) }
        }
        Text("Briefs use your active provider. On-device models work offline; cloud providers use your API quota.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange)
    }
}

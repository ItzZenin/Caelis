package com.caelis.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.caelis.app.data.Channel
import com.caelis.app.data.Message
import com.caelis.app.data.ProviderKind
import com.caelis.app.data.Role
import com.caelis.app.llm.LocalState
import com.caelis.app.ui.AppViewModel
import com.caelis.app.ui.components.CaelisIcons
import com.caelis.app.ui.components.CaelisLogo
import com.caelis.app.ui.components.MarkdownText
import com.caelis.app.ui.components.ThinkingDots
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(vm: AppViewModel, onOpenSettings: () -> Unit) {
    val drawer = rememberDrawerState(androidx.compose.material3.DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val channels by vm.channels.collectAsStateWithLifecycle()
    val current by vm.currentChannel.collectAsStateWithLifecycle()
    var newChannelDialog by remember { mutableStateOf(false) }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    CaelisLogo(36.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Channels", style = MaterialTheme.typography.titleLarge)
                }
                channels.forEach { c ->
                    NavigationDrawerItem(
                        label = { Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        icon = { Icon(if (c.id == Channel.MAIN) CaelisIcons.Flame else CaelisIcons.Hash, null, Modifier.size(20.dp)) },
                        selected = c.id == current,
                        onClick = { vm.selectChannel(c.id); scope.launch { drawer.close() } },
                        badge = if (c.id != Channel.MAIN) ({
                            IconButton(onClick = { vm.deleteChannel(c.id) }) { Icon(CaelisIcons.Trash, "Delete", Modifier.size(18.dp)) }
                        }) else null,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
                NavigationDrawerItem(
                    label = { Text("New channel") }, icon = { Icon(CaelisIcons.Plus, null) }, selected = false,
                    onClick = { newChannelDialog = true }, modifier = Modifier.padding(horizontal = 12.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Channels keep work streams apart. They all share the same memory.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 28.dp),
                )
            }
        },
    ) {
        ChatBody(vm, onMenu = { scope.launch { drawer.open() } }, onOpenSettings = onOpenSettings)
    }

    if (newChannelDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newChannelDialog = false },
            title = { Text("New channel") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Name, e.g. Launch plan") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.newChannel(name); newChannelDialog = false; scope.launch { drawer.close() } }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { newChannelDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ChatBody(vm: AppViewModel, onMenu: () -> Unit, onOpenSettings: () -> Unit) {
    val channels by vm.channels.collectAsStateWithLifecycle()
    val current by vm.currentChannel.collectAsStateWithLifecycle()
    val all by vm.messages.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val msgs = remember(all, current) { all.filter { it.channelId == current } }
    val isBusy = current in busy
    val listState = rememberLazyListState()

    LaunchedEffect(msgs.size, msgs.lastOrNull()?.text?.length) {
        if (msgs.isNotEmpty()) listState.animateScrollToItem(0)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {

        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onMenu) { Icon(CaelisIcons.Menu, "Channels") }
            Column(Modifier.weight(1f)) {
                Text(channels.firstOrNull { it.id == current }?.name ?: "Caelis", style = MaterialTheme.typography.titleLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                ProviderSwitcher(vm, onOpenSettings)
            }
            IconButton(onClick = { vm.briefNow(); vm.toast("Preparing your brief…") }) { Icon(CaelisIcons.Sun, "Brief me now") }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (msgs.isEmpty()) EmptyState(onSuggestion = { vm.send(it) })
            else LazyColumn(
                state = listState, reverseLayout = true, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(msgs.asReversed(), key = { it.id }) { m ->
                    MessageBubble(m, streaming = isBusy && m == msgs.last() && m.role == Role.ASSISTANT,
                        onRetry = if (m.error && m == msgs.last()) ({ vm.retry() }) else null,
                        modifier = Modifier.animateItem(fadeInSpec = tween(300), placementSpec = spring(stiffness = Spring.StiffnessMediumLow)))
                }
            }
        }

        Composer(isBusy, onSend = vm::send, onStop = vm::stop)
    }
}

@Composable
private fun ProviderSwitcher(vm: AppViewModel, onOpenSettings: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val local by vm.localState.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    val avail = remember(s) { vm.providers.available(s) }
    val active = remember(s) { vm.providers.activeConfig(s) }
    Box {
        Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable { open = true }.padding(vertical = 2.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val dot by animateColorAsState(
                when {
                    active == null -> MaterialTheme.colorScheme.error
                    active.kind == ProviderKind.LOCAL && local is LocalState.Loading -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.tertiary
                }, label = "dot")
            Box(Modifier.size(7.dp).background(dot, CircleShape))
            Spacer(Modifier.width(6.dp))
            AnimatedContent(active?.let { if (it.kind == ProviderKind.LOCAL) "On-device" else "${it.label} · ${it.model}" } ?: "No provider — tap to set up",
                transitionSpec = { (fadeIn() + slideInVertically { it }) togetherWith fadeOut() }, label = "prov") { label ->
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(CaelisIcons.ChevronDown, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            avail.forEach { c ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(c.label, fontWeight = if (c.id == active?.id) FontWeight.SemiBold else FontWeight.Normal)
                            Text(if (c.kind == ProviderKind.LOCAL) java.io.File(s.local.path).name else c.model,
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    leadingIcon = { Icon(if (c.kind == ProviderKind.LOCAL) CaelisIcons.Cpu else CaelisIcons.Sparkles, null) },
                    trailingIcon = { if (c.id == active?.id) Icon(CaelisIcons.Check, null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = { vm.setActive(c.id); open = false },
                )
            }
            if (avail.isNotEmpty()) HorizontalDivider()
            DropdownMenuItem(text = { Text("Manage providers…") }, leadingIcon = { Icon(CaelisIcons.Settings, null) },
                onClick = { open = false; onOpenSettings() })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyState(onSuggestion: (String) -> Unit) {
    val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
    val greeting = when (hour) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; else -> "Good evening" }
    Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CaelisLogo(120.dp)
        Spacer(Modifier.height(20.dp))
        Text(greeting, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text("Tell me what's on your plate. I'll keep track, remind you, and tell you the truth — including when I don't know.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "Plan my day",
                "Remind me to call mum at 6pm",
                "Help me draft an email",
                "What do you remember about me?",
            ).forEach { s ->
                AssistChip(onClick = { onSuggestion(s) }, label = { Text(s) },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainer))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageBubble(m: Message, streaming: Boolean, onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    val mine = m.role == Role.USER
    val time = remember(m.time) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(m.time)) }
    Row(modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Top) {
        if (!mine) {
            Box(Modifier.padding(top = 2.dp, end = 8.dp).size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center) { CaelisLogo(24.dp, alive = streaming) }
        }
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start, modifier = Modifier.widthIn(max = 330.dp)) {
            if (m.proactive) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
                    Icon(if (m.via == "Reminder") CaelisIcons.Bell else CaelisIcons.Sun, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(4.dp))
                    Text(if (m.via == "Reminder") "REMINDER" else "CAELIS REACHED OUT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            Surface(
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = if (mine) 18.dp else 4.dp, bottomEnd = if (mine) 4.dp else 18.dp),
                color = when {
                    m.error -> MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                    mine -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainer
                },
                border = if (m.proactive) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) else null,
            ) {
                Box(Modifier.animateContentSize(spring(stiffness = Spring.StiffnessMedium)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                    if (m.text.isEmpty() && streaming) ThinkingDots(Modifier.padding(vertical = 6.dp))
                    else MarkdownText(m.text, color = if (m.error) MaterialTheme.colorScheme.error
                        else if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                }
            }
            AnimatedVisibility(m.actions.isNotEmpty(), enter = fadeIn() + expandVertically()) {
                FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    m.actions.forEach { a ->
                        Row(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (a.startsWith("Remembered")) CaelisIcons.Brain else CaelisIcons.CircleCheck, null, Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            Spacer(Modifier.width(5.dp))
                            Text(a, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 2)
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(listOfNotNull(time, m.via?.takeIf { !mine && it != "Reminder" }).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 3.dp, start = 4.dp, end = 4.dp))
                if (onRetry != null) TextButton(onClick = onRetry, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(CaelisIcons.RefreshCw, null, Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)); Text("Retry")
                }
            }
        }
    }
}

@Composable
private fun Composer(busy: Boolean, onSend: (String) -> Unit, onStop: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.Bottom) {
        TextField(
            value = text, onValueChange = { text = it },
            placeholder = { Text("Message Caelis") },
            modifier = Modifier.weight(1f).clip(RoundedCornerShape(24.dp)),
            maxLines = 6,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        Spacer(Modifier.width(8.dp))
        val canSend = text.isNotBlank()
        val bg by animateColorAsState(
            if (busy || canSend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh, label = "sendbg")
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(bg)
                .clickable(enabled = busy || canSend) { if (busy) onStop() else { onSend(text); text = "" } },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(busy, transitionSpec = { scaleIn(tween(180)) togetherWith scaleOut(tween(120)) }, label = "send") { b ->
                Icon(if (b) CaelisIcons.Square else CaelisIcons.Send, if (b) "Stop" else "Send",
                    tint = if (busy || canSend) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

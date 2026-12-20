package com.caelis.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.caelis.app.ui.components.CaelisIcons
import com.caelis.app.ui.components.AnimatedLogo
import com.caelis.app.ui.screens.ChatScreen
import com.caelis.app.ui.screens.MemoryScreen
import com.caelis.app.ui.screens.SettingsScreen
import com.caelis.app.ui.screens.TasksScreen
import kotlinx.coroutines.delay

enum class Tab(val label: String, val icon: ImageVector) {
    Duet("Caelis", CaelisIcons.MessageCircle),
    Tasks("Tasks", CaelisIcons.ListTodo),
    Memory("Memory", CaelisIcons.Brain),
    Settings("Settings", CaelisIcons.Settings),
}

@Composable
fun CaelisRoot(vm: AppViewModel = viewModel()) {
    var splashDone by rememberSaveable { mutableStateOf(false) }
    AnimatedContent(splashDone, transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(400)) }, label = "splash") { done ->
        if (!done) Splash { splashDone = true } else Main(vm)
    }
}

@Composable
private fun Splash(onFinished: () -> Unit) {
    var showText by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize().background(
            Brush.radialGradient(listOf(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.background))
        ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedLogo(160.dp, onDone = { showText = true })
            Spacer(Modifier.height(28.dp))
            AnimatedVisibility(showText, enter = fadeIn(tween(700)) + slideInVertically(tween(700)) { it / 3 }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("CAELIS", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Text("caelis · in the heavens", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
        }
    }
    LaunchedEffect(showText) { if (showText) { delay(1100); onFinished() } }
}

@Composable
private fun Main(vm: AppViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.Duet) }
    val snackbar = remember { SnackbarHostState() }
    val toast by vm.toast.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val pending = tasks.count { it.status == com.caelis.app.data.TaskStatus.ACTIVE }
    LaunchedEffect(toast) { toast?.let { snackbar.showSnackbar(it); vm.toast(null) } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t, onClick = { tab = t },
                        icon = {
                            Box {
                                Icon(t.icon, t.label)
                                if (t == Tab.Tasks && pending > 0) {
                                    androidx.compose.material3.Badge(Modifier.align(Alignment.TopEnd).padding(start = 14.dp)) { Text("$pending") }
                                }
                            }
                        },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer),
                    )
                }
            }
        },
    ) { pad ->
        AnimatedContent(
            tab, modifier = Modifier.padding(pad),
            transitionSpec = { (fadeIn(tween(260)) + scaleIn(tween(260), initialScale = 0.98f)) togetherWith fadeOut(tween(160)) },
            label = "tabs",
        ) { t ->
            when (t) {
                Tab.Duet -> ChatScreen(vm, onOpenSettings = { tab = Tab.Settings })
                Tab.Tasks -> TasksScreen(vm)
                Tab.Memory -> MemoryScreen(vm)
                Tab.Settings -> SettingsScreen(vm)
            }
        }
    }
}

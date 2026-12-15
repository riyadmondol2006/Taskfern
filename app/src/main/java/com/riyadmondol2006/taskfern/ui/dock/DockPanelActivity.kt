package com.riyadmondol2006.taskfern.ui.dock

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.riyadmondol2006.taskfern.R
import com.riyadmondol2006.taskfern.TaskfernApp
import com.riyadmondol2006.taskfern.data.prefs.DockSide
import com.riyadmondol2006.taskfern.ui.alert.TodayListState
import com.riyadmondol2006.taskfern.ui.alert.TodayListViewModel
import com.riyadmondol2006.taskfern.ui.common.LocalSnackbarHost
import com.riyadmondol2006.taskfern.ui.common.TaskItem
import com.riyadmondol2006.taskfern.ui.common.taskfernViewModel
import com.riyadmondol2006.taskfern.ui.tasks.TaskEventsEffect
import com.riyadmondol2006.taskfern.ui.theme.TaskfernTheme
import com.riyadmondol2006.taskfern.widget.QuickAddDue
import com.riyadmondol2006.taskfern.widget.WidgetIntents

/**
 * What the edge dock opens: a small card with today's tasks over the app the user is in. An ordinary translucent
 * activity rather than an overlay, so Back, the keyboard and TalkBack work as usual.
 */
class DockPanelActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val settingsFlow = (application as TaskfernApp).container.settings.settings
        setContent {
            val settings by settingsFlow.collectAsState(initial = null)
            val s = settings ?: return@setContent
            TaskfernTheme(s.themeMode, s.dynamicColor, s.amoledBlack, s.accent) {
                val vm = taskfernViewModel { c, saved -> TodayListViewModel(c.tasks, c.appScope, saved) }
                DockPanel(
                    vm = vm,
                    side = s.dockSide,
                    position = s.dockPosition / 1000f,
                    onAdd = { startActivity(WidgetIntents.quickAdd(this, null, QuickAddDue.TODAY, "dock")) },
                    onOpenTask = { openApp(WidgetIntents.task(this, it)) },
                    onOpenApp = { openApp(WidgetIntents.today(this)) },
                    onClosed = ::finish,
                )
            }
        }
    }

    private fun openApp(intent: Intent) {
        startActivity(intent)
        finish()
    }
}

@Composable
private fun DockPanel(
    vm: TodayListViewModel,
    side: DockSide,
    position: Float,
    onAdd: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onOpenApp: () -> Unit,
    onClosed: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(vm) {
        vm.refreshDay()
        onPauseOrDispose { }
    }
    val snackbar = remember { SnackbarHostState() }
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    val close = { shown.targetState = false }
    LaunchedEffect(shown.isIdle, shown.currentState) { if (shown.isIdle && !shown.currentState && !shown.targetState) onClosed() }
    BackHandler { close() }

    val fromRight = side == DockSide.RIGHT
    CompositionLocalProvider(LocalSnackbarHost provides snackbar) {
        TaskEventsEffect(vm)
        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(shown, enter = fadeIn(tween(180)), exit = fadeOut(tween(120))) {
                Box(
                    // A plain tap target: TalkBack users have Back and the Close button instead of an unnamed area.
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).pointerInput(Unit) { detectTapGestures { close() } },
                )
            }
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                val maxPanelHeight = maxHeight * 0.75f
                AnimatedVisibility(
                    shown,
                    modifier = Modifier.align(BiasAlignment(if (fromRight) 1f else -1f, position * 2f - 1f)),
                    enter = slideInHorizontally(tween(220)) { if (fromRight) it else -it } + fadeIn(tween(220)),
                    exit = slideOutHorizontally(tween(140)) { if (fromRight) it else -it } + fadeOut(tween(140)),
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shadowElevation = 6.dp,
                        modifier = Modifier.padding(12.dp).widthIn(max = 360.dp).fillMaxWidth(0.9f).heightIn(max = maxPanelHeight),
                    ) { PanelContent(vm, state, onAdd, onOpenTask, onOpenApp, close) }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding())
        }
    }
}

@Composable
private fun PanelContent(
    vm: TodayListViewModel,
    state: TodayListState,
    onAdd: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onOpenApp: () -> Unit,
    onClose: () -> Unit,
) {
    Column(Modifier.padding(bottom = 12.dp)) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.today), style = MaterialTheme.typography.titleLarge)
                if (state.loaded) {
                    val left = state.rest.size
                    Text(
                        if (left == 0) stringResource(R.string.today_summary_clear) else pluralStringResource(R.plurals.today_summary_left, left, left),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, stringResource(R.string.action_close)) }
        }
        LazyColumn(
            Modifier.weight(1f, fill = false).fillMaxWidth().alpha(if (state.loaded) 1f else 0f),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(state.rest, key = { it.task.id }) { row ->
                TaskItem(row, onToggle = { vm.toggle(row) }, onClick = { onOpenTask(row.task.id) }, showList = false, subtasks = vm)
            }
            if (state.loaded && state.rest.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.dock_panel_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp),
                    )
                }
            }
        }
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onAdd, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { PanelButton(Icons.Filled.Add, stringResource(R.string.action_add_task)) }
            FilledTonalButton(onClick = onOpenApp, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                PanelButton(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.dock_panel_open))
            }
        }
    }
}

@Composable
private fun PanelButton(icon: ImageVector, text: String) {
    Icon(icon, null, Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

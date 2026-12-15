package com.riyadmondol2006.taskfern.ui.alert

import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.riyadmondol2006.taskfern.MainActivity
import com.riyadmondol2006.taskfern.R
import com.riyadmondol2006.taskfern.TaskfernApp
import com.riyadmondol2006.taskfern.data.db.TaskRow
import com.riyadmondol2006.taskfern.reminders.Notifications
import com.riyadmondol2006.taskfern.ui.common.EmptyState
import com.riyadmondol2006.taskfern.ui.common.Formatters
import com.riyadmondol2006.taskfern.ui.common.LocalSnackbarHost
import com.riyadmondol2006.taskfern.ui.common.SectionHeader
import com.riyadmondol2006.taskfern.ui.common.TaskItem
import com.riyadmondol2006.taskfern.ui.common.taskfernViewModel
import com.riyadmondol2006.taskfern.ui.tasks.TaskEventsEffect
import com.riyadmondol2006.taskfern.ui.theme.TaskfernTheme
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime

/**
 * The optional full-screen reminder: turns the screen on and shows the task that is due and the rest of today's list,
 * over the lock screen, so the next step is to start instead of swiping a notification away. Tasks can be ticked and
 * snoozed right here; anything that opens the app itself asks to unlock the phone first.
 *
 * Android opens it through the reminder's full-screen intent, only while the phone is locked or its screen is off.
 */
class ReminderAlertActivity : ComponentActivity() {
    /** The reminder that opened (or re-opened) the screen; a new object each time, so the same task can ring again. */
    private class Ring(val taskId: Long)

    private var ring by mutableStateOf<Ring?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
            // Newer versions use showWhenLocked and turnScreenOn from the manifest.
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // After a rotation the ViewModel still knows what is ringing.
        if (savedInstanceState == null) readRing(intent)
        val settingsFlow = (application as TaskfernApp).container.settings.settings
        setContent {
            val settings by settingsFlow.collectAsState(initial = null)
            val s = settings ?: return@setContent
            TaskfernTheme(s.themeMode, s.dynamicColor, s.amoledBlack, s.accent) {
                val vm = taskfernViewModel { c, saved -> TodayListViewModel(c.tasks, c.appScope, saved) { Notifications.recentReminderTaskIds(applicationContext) } }
                LaunchedEffect(ring) { ring?.let { vm.ring(it.taskId) } }
                AlertScreen(
                    vm = vm,
                    snoozeMinutes = s.snoozeMinutes,
                    onOpenTask = { openApp("taskfern://task/$it") },
                    onStart = { id -> Notifications.cancelTask(this, id); openApp("taskfern://focus/$id") },
                    onClose = ::finish,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readRing(intent)
    }

    private fun readRing(intent: Intent?) {
        intent?.getLongExtra(EXTRA_TASK_ID, -1)?.takeIf { it > 0 }?.let { ring = Ring(it) }
    }

    /** Opens [link] in the app. On a locked phone Android asks to unlock first; cancelling that stays here. */
    private fun openApp(link: String) {
        fun go() {
            startActivity(Intent(Intent.ACTION_VIEW, link.toUri(), this, MainActivity::class.java))
            finish()
        }
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (!keyguard.isKeyguardLocked) {
            go()
        } else {
            keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = go()
            })
        }
    }

    companion object {
        private const val EXTRA_TASK_ID = "task_id"

        fun intent(context: Context, taskId: Long): Intent = Intent(context, ReminderAlertActivity::class.java)
            .setData("taskfern://alert/$taskId".toUri()) // keeps the PendingIntents of different tasks apart
            .putExtra(EXTRA_TASK_ID, taskId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun pendingIntent(context: Context, taskId: Long, requestCode: Int): PendingIntent = PendingIntent.getActivity(
            context, requestCode, intent(context, taskId), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

@Composable
private fun AlertScreen(
    vm: TodayListViewModel,
    snoozeMinutes: Int,
    onOpenTask: (Long) -> Unit,
    onStart: (Long) -> Unit,
    onClose: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now by produceState(LocalTime.now(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = LocalTime.now()
                vm.refreshDay()
                delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
    }

    fun toggle(row: TaskRow) {
        Notifications.cancelTask(context, row.task.id)
        vm.toggle(row)
        vm.settle(row.task.id)
    }

    CompositionLocalProvider(LocalSnackbarHost provides snackbar) {
        TaskEventsEffect(vm)
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f).padding(top = 8.dp)) {
                        Text(Formatters.time(context, now), style = MaterialTheme.typography.displaySmall)
                        Text(
                            Formatters.longDate(LocalDate.now()),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, stringResource(R.string.action_close)) }
                }
            },
            bottomBar = {
                val next = state.next
                if (next != null) {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    ) {
                        if (state.ringing.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = {
                                    vm.snoozeRinging(snoozeMinutes).forEach { Notifications.cancelTask(context, it) }
                                    onClose()
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                            ) { ButtonLabel(Icons.Outlined.Snooze, stringResource(R.string.action_snooze_for, Formatters.shortDuration(context, snoozeMinutes))) }
                        }
                        Button(onClick = { onStart(next.task.id) }, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                            ButtonLabel(Icons.Outlined.PlayArrow, stringResource(R.string.alert_start))
                        }
                    }
                }
            },
        ) { padding ->
            if (!state.loaded) return@Scaffold
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                if (state.isEmpty) {
                    EmptyState(stringResource(R.string.today_all_done_title), stringResource(R.string.today_all_done_message))
                    return@Box
                }
                LazyColumn(
                    Modifier.widthIn(max = 640.dp).fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (state.ringing.isNotEmpty()) {
                        item(key = "now") { SectionHeader(stringResource(R.string.alert_now)) }
                        items(state.ringing, key = { it.task.id }) { row ->
                            TaskItem(row, onToggle = { toggle(row) }, onClick = { onOpenTask(row.task.id) }, subtasks = vm)
                        }
                    }
                    if (state.rest.isNotEmpty()) {
                        item(key = "rest") {
                            SectionHeader(stringResource(if (state.ringing.isEmpty()) R.string.today else R.string.alert_also_today), count = state.rest.size)
                        }
                        items(state.rest, key = { it.task.id }) { row ->
                            TaskItem(row, onToggle = { toggle(row) }, onClick = { onOpenTask(row.task.id) }, subtasks = vm)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ButtonLabel(icon: ImageVector, text: String) {
    Icon(icon, null, Modifier.size(20.dp))
    Spacer(Modifier.width(8.dp))
    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

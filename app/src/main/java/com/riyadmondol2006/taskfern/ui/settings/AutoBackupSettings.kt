package com.riyadmondol2006.taskfern.ui.settings

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.riyadmondol2006.taskfern.AppContainer
import com.riyadmondol2006.taskfern.R
import com.riyadmondol2006.taskfern.backup.BackupFolder
import com.riyadmondol2006.taskfern.data.prefs.Settings
import com.riyadmondol2006.taskfern.ui.common.taskfernViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AutoBackupViewModel(private val c: AppContainer) : ViewModel() {
    val settings = c.settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    /** Runs in the app scope: leaving the screen must not cut a backup off in the middle. */
    private fun run(onDone: (Boolean) -> Unit, work: suspend () -> Boolean) {
        if (!_running.compareAndSet(expect = false, update = true)) return
        c.appScope.launch {
            val ok = try {
                work()
            } finally {
                _running.value = false
            }
            withContext(Dispatchers.Main) { onDone(ok) }
        }
    }

    fun useFolder(tree: Uri, onDone: (Boolean) -> Unit) = run(onDone) { c.autoBackup.useFolder(tree) }
    fun backUpNow(onDone: (Boolean) -> Unit) = run(onDone) { c.autoBackup.runNow() }
    fun turnOff() { c.appScope.launch { c.autoBackup.turnOff() } }
    fun setDays(days: Int) { c.appScope.launch { c.settings.setAutoBackupDays(days) } }
    fun setKeep(count: Int) { c.appScope.launch { c.settings.setAutoBackupKeep(count) } }
}

/** Backup & restore → Automatic backup: one folder, how often, how many to keep, and an honest status line. */
@Composable
internal fun AutoBackupSettings(busy: Boolean, onMessage: (String) -> Unit) {
    val vm = taskfernViewModel { c, _ -> AutoBackupViewModel(c) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val running by vm.running.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val s = settings ?: return
    val report: (Boolean) -> Unit = { ok ->
        onMessage(resources.getString(if (ok) R.string.auto_backup_done else R.string.auto_backup_failed_now))
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.useFolder(uri, report)
    }
    SettingsGroup(stringResource(R.string.auto_backup_section)) {
        if (s.autoBackupFolder.isEmpty()) {
            ActionBlock(
                icon = Icons.Outlined.CreateNewFolder,
                title = stringResource(R.string.auto_backup_title),
                text = stringResource(R.string.auto_backup_summary),
            ) {
                Button(onClick = { picker.launch(null) }, enabled = !busy && !running) { Text(stringResource(R.string.auto_backup_choose)) }
            }
            return@SettingsGroup
        }
        FolderStatus(s)
        LabeledSegments(
            label = stringResource(R.string.auto_backup_every),
            options = listOf(1 to stringResource(R.string.auto_backup_daily), 7 to stringResource(R.string.auto_backup_weekly)),
            selected = s.autoBackupDays,
            onSelect = vm::setDays,
        )
        LabeledSegments(
            label = stringResource(R.string.auto_backup_keep),
            supporting = stringResource(if (s.autoBackupKeep == 1) R.string.auto_backup_keep_one_summary else R.string.auto_backup_keep_summary),
            options = Settings.BACKUP_KEEP_CHOICES.map {
                it to if (it == 1) stringResource(R.string.auto_backup_keep_one) else stringResource(R.string.auto_backup_keep_last, it)
            },
            selected = s.autoBackupKeep,
            onSelect = vm::setKeep,
        )
        FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.backUpNow(report) }, enabled = !busy && !running) { Text(stringResource(R.string.auto_backup_now)) }
            OutlinedButton(onClick = { picker.launch(s.autoBackupFolder.toUri()) }, enabled = !busy && !running) {
                Text(stringResource(R.string.auto_backup_change))
            }
            TextButton(onClick = vm::turnOff, enabled = !running) { Text(stringResource(R.string.auto_backup_turn_off)) }
        }
    }
}

@Composable
private fun FolderStatus(s: Settings) {
    val context: Context = LocalContext.current.applicationContext
    // Re-read after every backup, so a renamed or deleted folder shows.
    val name by produceState<String?>(null, s.autoBackupFolder, s.autoBackupLastAt, s.autoBackupFailed) {
        value = withContext(Dispatchers.IO) { BackupFolder(context, s.autoBackupFolder.toUri()).displayName() }
    }
    val colour = if (s.autoBackupFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    ListItem(
        headlineContent = { Text(name ?: stringResource(R.string.auto_backup_title)) },
        supportingContent = {
            Text(
                when {
                    s.autoBackupFailed -> stringResource(R.string.auto_backup_status_failed)
                    s.autoBackupLastAt > 0 -> stringResource(R.string.auto_backup_status_last, formatInstant(s.autoBackupLastAt))
                    else -> stringResource(R.string.auto_backup_status_waiting)
                },
                color = colour,
            )
        },
        leadingContent = {
            androidx.compose.material3.Icon(
                if (s.autoBackupFailed) Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircle, contentDescription = null,
                tint = if (s.autoBackupFailed) colour else MaterialTheme.colorScheme.primary,
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

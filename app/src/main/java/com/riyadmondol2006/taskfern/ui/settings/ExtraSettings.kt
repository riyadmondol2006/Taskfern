package com.riyadmondol2006.taskfern.ui.settings

import android.content.ClipData
import android.content.ClipDescription
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.ViewSidebar
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.riyadmondol2006.taskfern.BuildConfig
import com.riyadmondol2006.taskfern.R
import com.riyadmondol2006.taskfern.data.prefs.DockSide
import com.riyadmondol2006.taskfern.ui.common.ConfirmDialog
import kotlinx.coroutines.launch

/** Settings → Edge dock. */
@Composable
internal fun DockSettings(
    enabled: Boolean,
    side: DockSide,
    allowed: Boolean,
    onEnabled: (Boolean) -> Unit,
    onSide: (DockSide) -> Unit,
) {
    val context = LocalContext.current
    SettingsGroup(stringResource(R.string.settings_section_dock)) {
        SettingsSwitch(
            title = stringResource(R.string.settings_dock),
            summary = stringResource(R.string.settings_dock_summary),
            icon = Icons.AutoMirrored.Outlined.ViewSidebar,
            checked = enabled,
            onCheckedChange = onEnabled,
        )
        if (enabled && !allowed) {
            PermissionRow(
                icon = Icons.Outlined.Layers,
                title = stringResource(R.string.settings_dock_permission),
                ok = false,
                okText = stringResource(R.string.settings_status_allowed),
                notOkText = stringResource(R.string.settings_status_not_allowed),
                explanation = stringResource(R.string.settings_dock_permission_summary),
                action = stringResource(R.string.settings_allow) to { context.openDisplayOverApps() },
            )
        }
        if (enabled) {
            LabeledSegments(
                label = stringResource(R.string.settings_dock_side),
                supporting = stringResource(R.string.settings_dock_side_summary),
                options = listOf(
                    DockSide.LEFT to stringResource(R.string.settings_dock_left),
                    DockSide.RIGHT to stringResource(R.string.settings_dock_right),
                ),
                selected = side,
                onSelect = onSide,
            )
        }
    }
}

/** Settings → Automation: the opt-in broadcast other apps can add tasks with, and its secret code. */
@Composable
internal fun AutomationSettings(
    enabled: Boolean,
    code: String,
    onEnabled: (Boolean) -> Unit,
    onRenew: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var confirmRenew by remember { mutableStateOf(false) }
    SettingsGroup(stringResource(R.string.settings_section_automation)) {
        SettingsSwitch(
            title = stringResource(R.string.settings_automation),
            summary = stringResource(R.string.settings_automation_summary),
            icon = Icons.Outlined.SettingsRemote,
            checked = enabled,
            onCheckedChange = onEnabled,
        )
        if (enabled && code.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) {
                Text(stringResource(R.string.settings_automation_code), style = MaterialTheme.typography.bodyLarge)
                SelectionContainer {
                    Text(
                        code,
                        style = MaterialTheme.typography.bodyLarge,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
                Text(
                    stringResource(R.string.settings_automation_code_summary),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    FilledTonalButton(onClick = {
                        scope.launch {
                            clipboard.setClipEntry(secretClip(code))
                            // Android 13+ shows its own confirmation.
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) onMessage(resources.getString(R.string.settings_automation_copied))
                        }
                    }) { Text(stringResource(R.string.settings_automation_copy)) }
                    TextButton(onClick = { confirmRenew = true }) { Text(stringResource(R.string.settings_automation_renew)) }
                }
            }
        }
        SettingsItem(
            title = stringResource(R.string.settings_automation_help),
            summary = stringResource(R.string.settings_automation_help_summary),
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            onClick = {
                if (!context.openWebPage("${BuildConfig.REPO_URL}/blob/main/docs/AUTOMATION.md")) onMessage(resources.getString(R.string.about_no_browser))
            },
        )
    }
    if (confirmRenew) {
        ConfirmDialog(
            title = stringResource(R.string.settings_automation_renew_title),
            message = stringResource(R.string.settings_automation_renew_message),
            confirmLabel = stringResource(R.string.settings_automation_renew),
            onConfirm = onRenew,
            onDismiss = { confirmRenew = false },
        )
    }
}

/** Marked as sensitive so Android hides it in the clipboard preview. */
private fun secretClip(code: String): ClipEntry = ClipEntry(
    ClipData.newPlainText("Taskfern", code).apply {
        description.extras = PersistableBundle().apply {
            putBoolean(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE", true)
        }
    },
)

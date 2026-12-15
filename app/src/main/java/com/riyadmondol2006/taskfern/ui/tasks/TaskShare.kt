package com.riyadmondol2006.taskfern.ui.tasks

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.riyadmondol2006.taskfern.R
import com.riyadmondol2006.taskfern.data.db.TaskRow
import com.riyadmondol2006.taskfern.domain.TaskShareText
import com.riyadmondol2006.taskfern.ui.common.Formatters
import com.riyadmondol2006.taskfern.ui.common.LocalSnackbarHost
import com.riyadmondol2006.taskfern.ui.common.showMessage
import kotlinx.coroutines.launch

/** Returns a function that opens Android's share sheet with the given tasks as plain text. An empty title is left out. */
@Composable
fun rememberTaskShare(vm: TaskActionsViewModel): (title: String, rows: List<TaskRow>) -> Unit {
    val context = LocalContext.current
    val resources = LocalResources.current
    val snackbar = LocalSnackbarHost.current
    val scope = rememberCoroutineScope()
    return remember(vm, context, resources, snackbar, scope) {
        { title, rows ->
            if (rows.isEmpty()) {
                scope.showMessage(snackbar, resources.getString(R.string.tasks_share_empty))
            } else {
                scope.launch {
                    val shown = rows.take(TaskShareText.MAX_ITEMS)
                    val steps = vm.subtasksOf(shown)
                    val items = shown.map { row ->
                        val t = row.task
                        TaskShareText.Item(
                            title = t.title,
                            due = t.dueDate?.let { Formatters.taskDueLabel(context, t.dueScope, it, t.dueTime) },
                            steps = steps[t.id].orEmpty().map { TaskShareText.Step(it.title, it.done) },
                        )
                    }
                    val text = TaskShareText.build(title, items, rows.size) { resources.getQuantityString(R.plurals.tasks_share_more, it, it) }
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    if (title.isNotBlank()) send.putExtra(Intent.EXTRA_SUBJECT, title)
                    try {
                        context.startActivity(Intent.createChooser(send, resources.getString(R.string.tasks_share_title)))
                        vm.clearSelection()
                    } catch (_: ActivityNotFoundException) {
                        scope.showMessage(snackbar, resources.getString(R.string.shopping_share_unavailable))
                    }
                }
            }
        }
    }
}

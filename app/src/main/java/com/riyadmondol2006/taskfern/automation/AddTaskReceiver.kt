package com.riyadmondol2006.taskfern.automation

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.riyadmondol2006.taskfern.TaskfernApp
import com.riyadmondol2006.taskfern.widget.WidgetCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Adds one task for another app on this phone (Home Assistant's companion app, Tasker, MacroDroid…). The format is
 * described in docs/AUTOMATION.md and is a public interface: do not rename the action, the extras or the results.
 *
 * Off by default (the manifest entry is disabled), and nothing happens without the user's code.
 */
class AddTaskReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ADD_TASK) return
        val text = intent.readText(EXTRA_TEXT)
        val code = intent.readText(EXTRA_CODE)
        val container = (context.applicationContext as TaskfernApp).container
        // Senders that use an ordered broadcast (adb, Tasker) learn what happened; others are simply ignored.
        val wantsResult = isOrderedBroadcast
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val outcome = AddTaskIntake(container.tasks, container.settings).add(text, code)
                if (outcome is AddTaskIntake.Outcome.Added) {
                    // Arm the reminder and redraw widgets before Android may freeze this short-lived process.
                    container.reminders.rescheduleTasks(listOf(outcome.taskId))
                    container.widgets.refresh(WidgetCatalog.TASK_KINDS)
                }
                if (wantsResult) {
                    when (outcome) {
                        is AddTaskIntake.Outcome.Added -> pending.setResult(Activity.RESULT_OK, "added", null)
                        AddTaskIntake.Outcome.Off -> pending.setResult(RESULT_REJECTED, "automation is off", null)
                        AddTaskIntake.Outcome.WrongCode -> pending.setResult(RESULT_REJECTED, "wrong code", null)
                        AddTaskIntake.Outcome.NoText -> pending.setResult(RESULT_REJECTED, "no text", null)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    /** Automation apps may send a number or another simple type; hostile extras must not crash the app. */
    @Suppress("DEPRECATION") // the typed getters cannot read "whatever type it is"
    private fun Intent.readText(key: String): String? = try {
        extras?.get(key)?.toString()
    } catch (_: RuntimeException) {
        null
    }

    companion object {
        const val ACTION_ADD_TASK = "com.riyadmondol2006.taskfern.action.ADD_TASK"
        const val EXTRA_TEXT = "text"
        const val EXTRA_CODE = "code"
        const val RESULT_REJECTED = 1
    }
}

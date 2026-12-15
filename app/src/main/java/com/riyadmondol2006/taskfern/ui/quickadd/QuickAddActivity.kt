package com.riyadmondol2006.taskfern.ui.quickadd

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.riyadmondol2006.taskfern.TaskfernApp
import com.riyadmondol2006.taskfern.data.prefs.Settings
import com.riyadmondol2006.taskfern.domain.QuickAddLines
import com.riyadmondol2006.taskfern.ui.theme.TaskfernTheme

/**
 * Quick Add as its own small activity, shown over the home screen or another app. Opened by the Quick Add widget, the
 * "New task" launcher shortcut, the edge dock, the Android share sheet and the "Add to Taskfern" entry of Android's
 * text-selection menu (shared or selected text becomes the task title).
 */
class QuickAddActivity : ComponentActivity() {
    /** Counts the intents this activity was opened with; saved so that rotating keeps what was typed. */
    private var session by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        session = savedInstanceState?.getInt(STATE_SESSION) ?: 0
        val settingsFlow = (application as TaskfernApp).container.settings.settings
        setContent {
            val s by settingsFlow.collectAsState(initial = Settings())
            TaskfernTheme(s.themeMode, s.dynamicColor, s.amoledBlack, s.accent) {
                // Text shared while the sheet is already open starts a fresh entry with that text.
                key(session) { QuickAddSheet(defaults = remember { defaultsFrom(intent) }, onDismiss = { finish() }) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        session++
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_SESSION, session)
    }

    companion object {
        const val ACTION_QUICK_ADD = "com.riyadmondol2006.taskfern.action.QUICK_ADD"
        const val EXTRA_LIST_ID = "list_id"
        private const val STATE_SESSION = "session"
        /** "today", "tomorrow" or absent. */
        const val EXTRA_DUE = "due"

        fun defaultsFrom(intent: Intent?): QuickAddDefaults {
            if (intent == null) return QuickAddDefaults()
            val body = when (intent.action) {
                Intent.ACTION_SEND -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
                Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
                else -> null
            }?.toString().orEmpty()
            val subject = if (intent.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty() else ""
            // Only the text itself can be a list; a subject with a link below it is one thing to do.
            val lines = QuickAddLines.split(body).takeIf { it.size > 1 }.orEmpty()
            val due = intent.getStringExtra(EXTRA_DUE)
            return QuickAddDefaults(
                listId = intent.getLongExtra(EXTRA_LIST_ID, 0).takeIf { it > 0 },
                dueToday = due == "today",
                dueTomorrow = due == "tomorrow",
                text = "$subject $body".replace(Regex("\\s+"), " ").trim().take(QuickAddLines.MAX_LINE_LENGTH),
                lines = lines,
            )
        }
    }
}

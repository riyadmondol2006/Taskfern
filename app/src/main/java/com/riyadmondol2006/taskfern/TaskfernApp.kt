package com.riyadmondol2006.taskfern

import android.app.Application
import com.riyadmondol2006.taskfern.reminders.Notifications
import com.riyadmondol2006.taskfern.domain.LogicalDay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class TaskfernApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.createChannels(this)
        // Read the day start before anything computes "today" (receivers and widgets may start the process).
        runBlocking { LogicalDay.startMinutes = container.settings.current().dayStartMinutes }
        container.followDayStart()
        container.dock.start()
        // Startup housekeeping off the main thread. Reminders, notification buttons, widget taps and the daily jobs all
        // start the process too, so each step only does work when needed: built-in templates once, alarms re-armed
        // only if a force-stop or reboot wiped them, daily jobs enqueued only if missing (never replacing the job that
        // may have just started us), and widgets redrawn only when the day changed since they were last drawn.
        container.appScope.launch {
            val settings = container.settings.current()
            if (!settings.templatesSeeded) {
                container.templates.seedBuiltins()
                container.settings.setTemplatesSeeded(true)
            }
            container.reminders.repairIfLost()
            container.scheduleDailyWork(replace = false)
            // Also starts the updater that follows theme changes.
            container.widgets.refreshIfNewDay()
        }
    }
}

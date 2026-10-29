package com.riyadmondol2006.taskfern.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.riyadmondol2006.taskfern.data.db.TaskfernDatabase
import com.riyadmondol2006.taskfern.data.prefs.SettingsRepository
import com.riyadmondol2006.taskfern.data.repo.RoutineRepository
import com.riyadmondol2006.taskfern.data.repo.TaskDraft
import com.riyadmondol2006.taskfern.data.repo.TaskRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Process start re-arms alarms only when a force-stop or reboot wiped them. Uses the real AlarmManager. */
@RunWith(AndroidJUnit4::class)
class ReminderRepairTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: TaskfernDatabase
    private lateinit var tasks: TaskRepository
    private lateinit var scheduler: ReminderScheduler

    @Before fun setUp() {
        db = TaskfernDatabase.build(context, inMemory = true)
        // Ids far above anything the app's own database uses, so these alarms never touch real ones.
        db.openHelper.writableDatabase.execSQL("INSERT INTO sqlite_sequence(name, seq) VALUES('tasks', 900000000)")
        tasks = TaskRepository(db)
        scheduler = ReminderScheduler(context, tasks, RoutineRepository(db), SettingsRepository(context))
    }

    @After fun tearDown() = db.close()

    private fun alarm(id: Long): PendingIntent? = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_TASK).setData("taskfern://alarm/task/$id".toUri()),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
    )

    @Test fun nothingArmedMeansNothingToRepair() = runBlocking<Unit> {
        assertFalse(scheduler.repairIfLost())
    }

    @Test fun repairsOnlyAfterAlarmsWereWiped() = runBlocking<Unit> {
        val id = tasks.create(TaskDraft(title = "Renew passport", dueDate = LocalDate.now().plusYears(1), reminderOffsets = listOf(0)))
        scheduler.rescheduleTasks(listOf(id))
        assertNotNull(tasks.get(id)!!.nextReminderAt)
        assertNotNull(alarm(id))

        // Intact alarms: an ordinary process start does nothing.
        assertFalse(scheduler.repairIfLost())

        // A force-stop removes the alarm and its PendingIntent.
        alarm(id)!!.let { context.getSystemService(AlarmManager::class.java).cancel(it); it.cancel() }
        assertNull(alarm(id))

        assertTrue(scheduler.repairIfLost())
        assertNotNull(alarm(id))
        assertFalse(scheduler.repairIfLost())

        // Completing the task cancels the alarm and drops its PendingIntent.
        tasks.complete(id)
        scheduler.rescheduleTasks(listOf(id))
        assertNull(alarm(id))
        assertNull(tasks.get(id)!!.nextReminderAt)
    }
}

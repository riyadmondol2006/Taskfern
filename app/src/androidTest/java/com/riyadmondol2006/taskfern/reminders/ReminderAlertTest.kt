package com.riyadmondol2006.taskfern.reminders

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.riyadmondol2006.taskfern.data.db.TaskfernDatabase
import com.riyadmondol2006.taskfern.data.repo.TaskDraft
import com.riyadmondol2006.taskfern.data.repo.TaskRepository
import com.riyadmondol2006.taskfern.domain.LogicalDay
import com.riyadmondol2006.taskfern.ui.alert.TodayListState
import com.riyadmondol2006.taskfern.ui.alert.TodayListViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The full-screen reminder must show every reminder that just went off, not only the one Android opened it for. */
@RunWith(AndroidJUnit4::class)
class ReminderAlertTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private lateinit var db: TaskfernDatabase
    private lateinit var tasks: TaskRepository
    private val posted = mutableListOf<Long>()

    @Before fun setUp() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        assumeTrue(Notifications.canPost(context))
        db = TaskfernDatabase.build(context, inMemory = true)
        // Ids far above anything the app's own database uses, so these notifications never replace real ones.
        db.openHelper.writableDatabase.execSQL("INSERT INTO sqlite_sequence(name, seq) VALUES('tasks', 800000000)")
        tasks = TaskRepository(db)
    }

    @After fun tearDown() {
        posted.forEach { Notifications.cancelTask(context, it) }
        if (::db.isInitialized) db.close()
    }

    private suspend fun remind(title: String): Long {
        val id = tasks.create(TaskDraft(title, dueDate = LogicalDay.today()))
        posted += id
        Notifications.showTaskReminder(context, tasks.get(id)!!, snoozeMinutes = 30)
        return id
    }

    private suspend fun TodayListViewModel.await(what: (TodayListState) -> Boolean): TodayListState =
        withTimeout(10_000) { state.first { it.loaded && what(it) } }

    @Test fun remindersOfTheSameMinuteRingTogether() = runBlocking<Unit> {
        val first = remind("Pack lunch")
        val second = remind("Feed the cat")
        tasks.create(TaskDraft("No reminder", dueDate = LogicalDay.today()))
        val vm = TodayListViewModel(tasks, CoroutineScope(Dispatchers.Default), SavedStateHandle()) { Notifications.recentReminderTaskIds(context) }

        vm.ring(second) // Android opened the screen for this one
        val ringing = vm.await { it.ringing.size == 2 }
        assertEquals(setOf(first, second), ringing.ringing.map { it.task.id }.toSet())
        assertEquals(listOf("No reminder"), ringing.rest.map { it.task.title })

        // One more goes off while the screen is open.
        val third = remind("Lock the door")
        tasks.setNextReminderAt(third, null) // what the alarm receiver does after posting
        vm.await { it.ringing.size == 3 }

        val before = System.currentTimeMillis()
        assertEquals(setOf(first, second, third), vm.snoozeRinging(30).toSet())
        withTimeout(10_000) { tasks.observeOpenRows().first { rows -> rows.count { it.task.snoozeUntil != null } == 3 } }
        assertTrue(tasks.get(first)!!.snoozeUntil!! >= before + 30 * 60_000L)
    }

    @Test fun aSettledTaskLeavesTheTop() = runBlocking<Unit> {
        val id = tasks.create(TaskDraft("Water plants", dueDate = LogicalDay.today()))
        val vm = TodayListViewModel(tasks, CoroutineScope(Dispatchers.Default), SavedStateHandle())
        vm.ring(id)
        vm.ring(id) // the same reminder twice is still one task
        assertEquals(1, vm.await { it.ringing.isNotEmpty() }.ringing.size)
        assertNotNull(vm.state.value.next)
        vm.settle(id)
        assertEquals(id, vm.await { it.ringing.isEmpty() && it.rest.isNotEmpty() }.rest.single().task.id)
    }
}

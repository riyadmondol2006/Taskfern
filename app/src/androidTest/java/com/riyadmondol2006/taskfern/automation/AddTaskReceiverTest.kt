package com.riyadmondol2006.taskfern.automation

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.riyadmondol2006.taskfern.TaskfernApp
import com.riyadmondol2006.taskfern.domain.LogicalDay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalTime
import kotlin.coroutines.resume

/** Sends the real broadcast to the real manifest receiver, the way an automation app does. */
@RunWith(AndroidJUnit4::class)
class AddTaskReceiverTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val container = (context.applicationContext as TaskfernApp).container
    private val marker = "automation-test-${System.nanoTime()}"

    private data class Reply(val code: Int, val data: String?)

    @Before fun turnOn() = runBlocking { container.setAutomationEnabled(true) }

    @After fun cleanUp() = runBlocking {
        container.setAutomationEnabled(false)
        container.tasks.deleteForever(added().map { it.id })
    }

    private suspend fun added() = container.database.taskDao().exportTasks().filter { marker in it.title }

    private suspend fun code() = container.settings.current().automationCode

    private suspend fun send(extras: Bundle): Reply = withTimeout(20_000) {
        suspendCancellableCoroutine { c ->
            context.sendOrderedBroadcast(
                Intent(AddTaskReceiver.ACTION_ADD_TASK).setPackage(context.packageName).putExtras(extras),
                null,
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) = c.resume(Reply(resultCode, resultData))
                },
                null, NOBODY, null, null,
            )
        }
    }

    private suspend fun send(text: String?, code: String?): Reply = send(Bundle().apply {
        text?.let { putString("text", it) }
        code?.let { putString("code", it) }
    })

    @Test fun addsATaskLikeQuickAddWould() = runBlocking {
        assertEquals(Reply(Activity.RESULT_OK, "added"), send("$marker buy cheese\n tomorrow 6pm #groceries !!", code()))
        val task = added().single()
        assertEquals("$marker buy cheese", task.title)
        assertEquals(LogicalDay.today().plusDays(1), task.dueDate)
        assertEquals(LocalTime.of(18, 0), task.dueTime)
        assertEquals(listOf("groceries"), task.tagList)
        assertEquals(2, task.priority)
        // The reminder was armed before the receiver finished.
        if (container.settings.current().autoReminder) assertNotNull(task.nextReminderAt)
    }

    @Test fun rejectsAWrongMissingOrOldCode() = runBlocking {
        val old = code()
        val rejected = Reply(AddTaskReceiver.RESULT_REJECTED, "wrong code")
        assertEquals(rejected, send("$marker one", "nope"))
        assertEquals(rejected, send("$marker two", null))
        assertEquals(rejected, send("$marker three", ""))
        container.renewAutomationCode()
        assertEquals(rejected, send("$marker four", old))
        assertTrue(added().isEmpty())
    }

    @Test fun survivesMissingAndOddExtras() = runBlocking {
        val code = code()
        assertEquals("no text", send(null, code).data)
        assertEquals("no text", send("   \n ", code).data)
        // Home Assistant turns digits-only text into a number.
        assertEquals("added", send(Bundle().apply { putInt("text", 112233); putString("code", code) }).data)
        val numeric = container.database.taskDao().exportTasks().single { it.title == "112233" }
        container.tasks.deleteForever(listOf(numeric.id))
        assertEquals("added", send(marker + "x".repeat(20_000), code).data)
        assertEquals(500, added().single().title.length)
    }

    @Test fun nothingIsDeliveredWhileOff() = runBlocking {
        val code = code()
        container.setAutomationEnabled(false)
        assertEquals(Reply(NOBODY, null), send("$marker off", code))
        assertTrue(added().isEmpty())
        // Turning it on again keeps the code, so senders need no change.
        container.setAutomationEnabled(true)
        assertEquals(code, code())
    }

    private companion object {
        /** Result code that stays when no receiver handled the broadcast. */
        const val NOBODY = 77
    }
}

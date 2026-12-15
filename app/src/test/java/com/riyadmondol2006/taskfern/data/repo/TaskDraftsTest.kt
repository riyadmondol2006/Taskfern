package com.riyadmondol2006.taskfern.data.repo

import com.riyadmondol2006.taskfern.data.db.DueScope
import com.riyadmondol2006.taskfern.domain.QuickAddParser
import com.riyadmondol2006.taskfern.domain.recurrence.Frequency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class TaskDraftsTest {
    private val today = LocalDate.of(2026, 12, 16) // a Wednesday

    private fun text(s: String, autoReminder: Boolean = true, choices: TaskDrafts.Choices = TaskDrafts.Choices()) =
        TaskDrafts.fromText(s, today, weekStartsMonday = true, autoReminder = autoReminder, choices = choices)

    /** The broadcast and the form must agree: the form is the same mapping with nothing picked on its chips. */
    @Test fun theSameTextMakesTheSameTaskEverywhere() {
        val line = "buy cheese tomorrow 6pm #groceries"
        val fromBroadcast = text(line)
        val fromForm = TaskDrafts.from(QuickAddParser.parse(line, today, true), autoReminder = true, choices = TaskDrafts.Choices())
        assertEquals(fromForm, fromBroadcast)
        assertEquals(
            TaskDraft(
                title = "buy cheese", dueDate = today.plusDays(1), dueTime = LocalTime.of(18, 0), tags = listOf("groceries"),
                reminderOffsets = listOf(0),
            ),
            fromBroadcast,
        )
    }

    @Test fun lateEveningsUseTheLogicalDay() {
        // At 1 AM with a 4 AM day start the caller passes yesterday's date, and "tomorrow" follows it.
        val draft = TaskDrafts.fromText("call mum tomorrow", today.minusDays(1), true, true)
        assertEquals(today, draft.dueDate)
    }

    @Test fun weekStartDecidesWhenThisWeekEnds() {
        assertEquals(DayOfWeek.SUNDAY, TaskDrafts.fromText("tidy up this week", today, true, true).dueDate!!.dayOfWeek)
        assertEquals(DayOfWeek.SATURDAY, TaskDrafts.fromText("tidy up this week", today, false, true).dueDate!!.dayOfWeek)
    }

    @Test fun remindersFollowTheSettingAndNeedADate() {
        assertEquals(emptyList<Int>(), text("water plants today", autoReminder = false).reminderOffsets)
        assertEquals(listOf(0), text("water plants today").reminderOffsets)
        assertEquals(emptyList<Int>(), text("water plants").reminderOffsets)
        assertEquals(listOf(0), text("water plants today", autoReminder = false, choices = TaskDrafts.Choices(reminder = true)).reminderOffsets)
    }

    @Test fun choicesWinOverTheTextAndTheTextOverTheScreen() {
        val screen = today.plusDays(9)
        assertEquals(screen, text("plan trip", choices = TaskDrafts.Choices(defaultDate = screen)).dueDate)
        assertEquals(today.plusDays(1), text("plan trip tomorrow", choices = TaskDrafts.Choices(defaultDate = screen)).dueDate)
        assertEquals(today, text("plan trip tomorrow", choices = TaskDrafts.Choices(date = today, defaultDate = screen)).dueDate)
        assertNull(text("plan trip tomorrow", choices = TaskDrafts.Choices(dateCleared = true, defaultDate = screen)).dueDate)
        assertEquals(1, text("plan trip !!!", choices = TaskDrafts.Choices(priority = 1)).priority)
        assertEquals(3, text("plan trip !!!").priority)
    }

    @Test fun plansHaveNoTime() {
        val draft = text("read a book this month", choices = TaskDrafts.Choices(time = LocalTime.NOON))
        assertEquals(DueScope.MONTH, draft.dueScope)
        assertNull(draft.dueTime)
        // A day picked by hand replaces the plan.
        assertEquals(DueScope.DAY, text("read a book this month", choices = TaskDrafts.Choices(date = today)).dueScope)
    }

    @Test fun repeatsCanBeDropped() {
        assertEquals(Frequency.DAILY, text("stretch every day").recurrence!!.frequency)
        assertNull(text("stretch every day", choices = TaskDrafts.Choices(repeatDropped = true)).recurrence)
    }
}

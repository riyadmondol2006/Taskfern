package com.riyadmondol2006.taskfern.data.repo

import com.riyadmondol2006.taskfern.data.db.DueScope
import com.riyadmondol2006.taskfern.domain.QuickAddParser
import java.time.LocalDate
import java.time.LocalTime

/**
 * Turns what [QuickAddParser] understood into the task to create. Every way of adding a task from one line of text goes
 * through here (the Quick Add form, pasted lines, the automation broadcast), so the same text always makes the same task.
 */
object TaskDrafts {

    /** What the user picked on top of the text. The defaults mean "nothing picked": the text speaks for itself. */
    data class Choices(
        val date: LocalDate? = null,
        /** [DueScope] of [date]. */
        val dateScope: Int = DueScope.DAY,
        /** "No date" was chosen: ignore both the text's date and [defaultDate]. */
        val dateCleared: Boolean = false,
        /** The screen's own date (Today, a calendar day), used only when neither the text nor the user gave one. */
        val defaultDate: LocalDate? = null,
        val time: LocalTime? = null,
        /** 0 = not picked. */
        val priority: Int = 0,
        /** null = follow the "Remind me when I set a due date" setting. */
        val reminder: Boolean? = null,
        val repeatDropped: Boolean = false,
        val listId: Long? = null,
    )

    fun from(parsed: QuickAddParser.Result, autoReminder: Boolean, choices: Choices = Choices()): TaskDraft {
        val date = if (choices.dateCleared) null else choices.date ?: parsed.date ?: choices.defaultDate
        val scope = when {
            date == null -> DueScope.DAY
            choices.date != null -> choices.dateScope
            parsed.date != null -> parsed.scope
            else -> DueScope.DAY
        }
        val remind = (choices.reminder ?: autoReminder) && date != null
        return TaskDraft(
            title = parsed.title.trim(),
            listId = choices.listId,
            priority = if (choices.priority != 0) choices.priority else parsed.priority ?: 0,
            dueDate = date,
            dueTime = (choices.time ?: parsed.time).takeIf { date != null && scope == DueScope.DAY },
            dueScope = scope,
            tags = parsed.tags,
            recurrence = if (choices.repeatDropped) null else parsed.recurrence,
            reminderOffsets = if (remind) listOf(0) else emptyList(),
        )
    }

    /** Parses one line and builds its task. [today] is the user's logical day, so late evenings agree with the app. */
    fun fromText(
        text: String,
        today: LocalDate,
        weekStartsMonday: Boolean,
        autoReminder: Boolean,
        choices: Choices = Choices(),
    ): TaskDraft = from(QuickAddParser.parse(text, today, weekStartsMonday), autoReminder, choices)
}

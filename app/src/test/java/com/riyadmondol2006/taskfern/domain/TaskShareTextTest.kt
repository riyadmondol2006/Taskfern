package com.riyadmondol2006.taskfern.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskShareTextTest {
    private val more: (Int) -> String = { "… and $it more" }

    @Test fun listsTasksWithDueLabelsAndSteps() {
        val text = TaskShareText.build(
            "Errands",
            listOf(
                TaskShareText.Item("Post letter", "Tomorrow 9:00"),
                TaskShareText.Item("Groceries", null, listOf(TaskShareText.Step("Milk", true), TaskShareText.Step("Bread", false))),
            ),
            more = more,
        )
        assertEquals("Errands\n\n• Post letter (Tomorrow 9:00)\n• Groceries\n    ✓ Milk\n    – Bread", text)
    }

    @Test fun aSelectionHasNoHeading() {
        assertEquals("• One", TaskShareText.build("", listOf(TaskShareText.Item("One")), more = more))
    }

    @Test fun longListsAreCutAndCounted() {
        val items = List(TaskShareText.MAX_ITEMS + 5) { TaskShareText.Item("Task $it") }
        assertTrue(TaskShareText.build("All", items, more = more).endsWith("… and 5 more"))
        assertTrue(TaskShareText.build("All", items.take(TaskShareText.MAX_ITEMS), total = 1000, more = more).endsWith("… and 700 more"))
    }
}

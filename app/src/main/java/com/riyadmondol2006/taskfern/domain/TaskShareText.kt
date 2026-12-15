package com.riyadmondol2006.taskfern.domain

/** Plain-text version of a task list for Android's share sheet. Notes are left out: they may be private. */
object TaskShareText {
    data class Step(val title: String, val done: Boolean)
    data class Item(val title: String, val due: String? = null, val steps: List<Step> = emptyList())

    /** Very large texts make the share sheet fail, so long lists are cut here and the rest is counted. */
    const val MAX_ITEMS = 300
    private const val MAX_TITLE = 500

    /** [total] is the size of the whole list when [items] was already cut; [more] words "and 12 more". */
    fun build(title: String, items: List<Item>, total: Int = items.size, more: (Int) -> String): String = buildString {
        val shown = items.take(MAX_ITEMS)
        if (title.isNotBlank()) append(title.trim()).append("\n\n")
        shown.forEachIndexed { i, item ->
            if (i > 0) append('\n')
            append("• ").append(item.title.trim().take(MAX_TITLE))
            if (!item.due.isNullOrBlank()) append(" (").append(item.due).append(')')
            item.steps.forEach { step ->
                append("\n    ").append(if (step.done) "✓ " else "– ").append(step.title.trim().take(MAX_TITLE))
            }
        }
        val left = total - shown.size
        if (left > 0) append("\n").append(more(left))
    }
}

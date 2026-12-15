package com.riyadmondol2006.taskfern.domain

/**
 * Splits pasted or shared text into one entry per line, for adding a whole list at once. List markers ("-", "•", "1.",
 * "[ ]", "☐") are dropped, as are blank lines and lines without any letter or digit (such as "---").
 */
object QuickAddLines {
    /** Far more than anyone pastes on purpose; stops a pasted article from becoming hundreds of tasks. */
    const val MAX_LINES = 50
    const val MAX_LINE_LENGTH = 500

    private val marker = Regex("""^(?:[-–—*+•‣◦·▪]\s+|\d{1,3}[.)]\s+|\[[ xX]?]\s*|[☐☑☒✓✔✅]\s*)""")

    fun split(text: String): List<String> = text.lineSequence()
        .map(::clean)
        .filter { line -> line.any(Char::isLetterOrDigit) }
        .take(MAX_LINES)
        .toList()

    private fun clean(line: String): String {
        var s = line.trim()
        // Markers can be stacked: "- [ ] Buy milk".
        repeat(3) {
            val m = marker.find(s) ?: return@repeat
            s = s.substring(m.range.last + 1).trim()
        }
        return s.take(MAX_LINE_LENGTH).trim()
    }
}

package com.riyadmondol2006.taskfern.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickAddLinesTest {
    @Test fun dropsListMarkersAndBlankLines() {
        val pasted = """
            - Milk
            * Bread

            • Eggs
            1. Call the bank
            2) Post letter
            - [ ] Book dentist
            [x] Pay rent
            ☐ Water plants
            – Dash item
            ---
        """.trimIndent()
        assertEquals(
            listOf("Milk", "Bread", "Eggs", "Call the bank", "Post letter", "Book dentist", "Pay rent", "Water plants", "Dash item"),
            QuickAddLines.split(pasted),
        )
    }

    @Test fun keepsNumbersThatArePartOfTheText() {
        assertEquals(listOf("2 eggs", "10.30 meeting", "-5 degrees: cover plants", "3D print"), QuickAddLines.split("2 eggs\n10.30 meeting\n-5 degrees: cover plants\n3D print"))
    }

    @Test fun handlesWindowsLineEndingsAndOtherScripts() {
        assertEquals(listOf("দুধ কিনুন", "牛乳", "Хлеб"), QuickAddLines.split("দুধ কিনুন\r\n牛乳\r\n\r\nХлеб"))
    }

    @Test fun oneLineOrNothingIsNotAList() {
        assertEquals(listOf("Just this"), QuickAddLines.split("Just this\n\n"))
        assertEquals(emptyList<String>(), QuickAddLines.split(" \n---\n• \n"))
        assertEquals(emptyList<String>(), QuickAddLines.split(""))
    }

    @Test fun isCapped() {
        val lines = QuickAddLines.split((1..500).joinToString("\n") { "Task $it " + "x".repeat(900) })
        assertEquals(QuickAddLines.MAX_LINES, lines.size)
        assertEquals(QuickAddLines.MAX_LINE_LENGTH, lines.maxOf { it.length })
    }
}

package com.riyadmondol2006.taskfern.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomationCodeTest {
    @Test fun codesAreLongUnambiguousAndNeverLookLikeANumber() {
        val codes = List(500) { AutomationCode.generate() }
        assertEquals(500, codes.toSet().size)
        assertTrue(codes.all { Regex("[a-hjkmnp-z][a-hjkmnp-z2-9]{19}").matches(it) })
    }

    @Test fun onlyTheExactCodeMatches() {
        val code = AutomationCode.generate()
        assertTrue(AutomationCode.matches(code, code))
        assertTrue(AutomationCode.matches(code, " $code\n")) // pasted with a stray space
        assertFalse(AutomationCode.matches(code, code.dropLast(1)))
        assertFalse(AutomationCode.matches(code, code.uppercase()))
        assertFalse(AutomationCode.matches(code, ""))
        assertFalse(AutomationCode.matches(code, null))
    }

    @Test fun anUnsetCodeNeverMatches() {
        assertFalse(AutomationCode.matches("", ""))
        assertFalse(AutomationCode.matches("", null))
    }
}

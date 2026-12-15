package com.riyadmondol2006.taskfern.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AutoBackupPlanTest {
    private val day = LocalDate.of(2026, 12, 16)

    @Test fun dueDailyAndWeekly() {
        assertTrue(AutoBackupPlan.isDue(null, day, 1))
        assertFalse(AutoBackupPlan.isDue(day, day, 1))
        assertTrue(AutoBackupPlan.isDue(day.minusDays(1), day, 1))
        assertFalse(AutoBackupPlan.isDue(day.minusDays(6), day, 7))
        assertTrue(AutoBackupPlan.isDue(day.minusDays(7), day, 7))
        assertTrue(AutoBackupPlan.isDue(day.minusDays(90), day, 7))
    }

    @Test fun aClockThatWasWrongDoesNotStopBackups() {
        assertTrue(AutoBackupPlan.isDue(day.plusYears(3), day, 7))
    }

    @Test fun oneFileIsReplacedAndSeveralAreDated() {
        assertEquals("taskfern-auto.json", AutoBackupPlan.fileName(day, 1))
        assertEquals("taskfern-auto-2026-12-16.json", AutoBackupPlan.fileName(day, 7))
    }

    @Test fun onlyOldAutomaticBackupsExpire() {
        val auto = (1..10).map { "taskfern-auto-2026-12-%02d.json".format(it) }
        val others = listOf(
            "taskfern-auto.json", "taskfern-backup-2020-01-01.json", "taskfern-auto-2020-01-01 (1).json",
            "taskfern-auto-2020-01-01.sync-conflict-20260101-000000-ABC.json", "holiday.jpg", "xtaskfern-auto-2020-01-01.json",
        )
        assertEquals(listOf("taskfern-auto-2026-12-03.json", "taskfern-auto-2026-12-02.json", "taskfern-auto-2026-12-01.json"), AutoBackupPlan.expired((auto + others).shuffled(), 7))
        assertEquals(emptyList<String>(), AutoBackupPlan.expired(auto + others, 30))
    }

    @Test fun switchingToOneFileDeletesNothing() {
        assertEquals(emptyList<String>(), AutoBackupPlan.expired(listOf("taskfern-auto-2026-12-01.json", "taskfern-auto-2026-12-02.json"), 1))
    }
}

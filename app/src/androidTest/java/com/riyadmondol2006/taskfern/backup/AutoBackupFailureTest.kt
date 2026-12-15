package com.riyadmondol2006.taskfern.backup

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.riyadmondol2006.taskfern.TaskfernApp
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import androidx.core.net.toUri

/** A folder that is gone must be reported, never crash the nightly job. Saving for real is checked by hand (TESTING.md). */
@RunWith(AndroidJUnit4::class)
class AutoBackupFailureTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val container = (context.applicationContext as TaskfernApp).container
    private val gone = "content://com.android.externalstorage.documents/tree/primary%3ANoSuchFolder"

    private var mine = false

    /** On a phone where someone set up a real folder in the debug app, leave it alone. */
    @Before fun onlyWithoutARealFolder() = runBlocking {
        assumeTrue(container.settings.current().autoBackupFolder.isEmpty())
        mine = true
    }

    @After fun cleanUp() = runBlocking { if (mine) container.autoBackup.turnOff() }

    @Test fun aLostFolderIsRecorded() = runBlocking {
        container.settings.setAutoBackupFolder(gone)
        container.autoBackup.runIfDue()
        assertTrue(container.settings.current().autoBackupFailed)
        assertEquals(0L, container.settings.current().autoBackupLastAt)
        assertNull(BackupFolder(context, gone.toUri()).displayName())
    }

    @Test fun offMeansNothingHappens() = runBlocking {
        container.autoBackup.runIfDue()
        assertFalse(container.autoBackup.runNow())
        assertFalse(container.settings.current().autoBackupFailed)
    }
}

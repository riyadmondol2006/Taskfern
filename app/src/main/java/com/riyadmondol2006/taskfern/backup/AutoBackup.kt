package com.riyadmondol2006.taskfern.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.net.toUri
import com.riyadmondol2006.taskfern.data.prefs.SettingsRepository
import com.riyadmondol2006.taskfern.domain.LogicalDay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Pure rules of automatic backups: when one is due, what it is called and which old ones go. */
object AutoBackupPlan {
    /** The one file that is replaced each time when only one backup is kept. */
    const val SINGLE_FILE = "taskfern-auto.json"

    // Manual exports are called taskfern-backup-…, so tidying up can never touch them.
    private val dated = Regex("""taskfern-auto-\d{4}-\d{2}-\d{2}\.json""")

    fun fileName(day: LocalDate, keep: Int): String = if (keep <= 1) SINGLE_FILE else "taskfern-auto-$day.json"

    /** Due on the first day, then every [everyDays] days. A last backup in the future (clock was wrong) counts as none. */
    fun isDue(last: LocalDate?, today: LocalDate, everyDays: Int): Boolean =
        last == null || last.isAfter(today) || !last.plusDays(everyDays.toLong()).isAfter(today)

    /** Names of dated automatic backups beyond the newest [keep]. Only files Taskfern named itself are ever listed. */
    fun expired(names: Collection<String>, keep: Int): List<String> =
        if (keep <= 1) emptyList() else names.filter(dated::matches).distinct().sortedDescending().drop(keep)
}

/** A folder the user picked with Android's folder picker. Blocking calls; use them off the main thread. */
class BackupFolder(private val context: Context, private val tree: Uri) {
    private val resolver = context.contentResolver

    private data class Entry(val uri: Uri, val name: String)

    fun isAccessible(): Boolean = resolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission && it.isReadPermission }

    /** The folder's name as shown in the file picker, or null when it is gone. */
    fun displayName(): String? = try {
        val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        resolver.query(folder, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    } catch (_: RuntimeException) {
        null // SecurityException, IllegalArgumentException: no longer reachable
    }

    private fun entries(): List<Entry> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val cursor = resolver.query(children, columns, null, null, null) ?: throw BackupIoException("The folder could not be read.")
        return cursor.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    add(Entry(DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)), name))
                }
            }
        }
    }

    /** Creates or replaces [name] and reads it back, so a full disk or a broken provider counts as a failure. */
    fun write(name: String, bytes: ByteArray) {
        val target = entries().firstOrNull { it.name == name }?.uri ?: run {
            val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            DocumentsContract.createDocument(resolver, folder, "application/json", name)
                ?: throw BackupIoException("The backup file could not be created.")
        }
        resolver.openForReplacing(target).use { it.write(bytes) }
        val written = resolver.openInputStream(target)?.use { it.readBytes() }
        if (written == null || !written.contentEquals(bytes)) throw BackupIoException("The backup file was not saved completely.")
    }

    /** Deletes what [AutoBackupPlan.expired] says. A file that cannot be deleted is left; the backup itself worked. */
    fun deleteExpired(keep: Int) {
        val entries = entries()
        val expired = AutoBackupPlan.expired(entries.map { it.name }, keep).toSet()
        entries.filter { it.name in expired }.forEach { e ->
            runCatching { DocumentsContract.deleteDocument(resolver, e.uri) }.onFailure { Log.w(TAG, "Old backup kept", it) }
        }
    }

    private companion object {
        const val TAG = "TaskfernBackup"
    }
}

/**
 * Writes the normal JSON backup into a folder the user chose once, daily or weekly. It has no job of its own: the
 * nightly job that already runs just after the day starts calls [runIfDue], so automatic backups cost no extra wake-up.
 */
class AutoBackup(private val context: Context, private val service: BackupService, private val settings: SettingsRepository) {
    private val mutex = Mutex()

    /** Keeps access to [tree] across restarts, remembers it and makes the first backup right away. */
    suspend fun useFolder(tree: Uri): Boolean {
        val previous = settings.current().autoBackupFolder
        try {
            context.contentResolver.takePersistableUriPermission(tree, ACCESS)
        } catch (e: SecurityException) {
            Log.w(TAG, "The folder does not allow lasting access", e)
            return false
        }
        settings.setAutoBackupFolder(tree.toString())
        if (previous.isNotEmpty() && previous != tree.toString()) release(previous)
        return runNow()
    }

    /** Stops automatic backups and gives the folder permission back. Existing backup files stay. */
    suspend fun turnOff() {
        val folder = settings.current().autoBackupFolder
        settings.setAutoBackupFolder("")
        if (folder.isNotEmpty()) release(folder)
    }

    private fun release(folder: String) {
        try {
            context.contentResolver.releasePersistableUriPermission(folder.toUri(), ACCESS)
        } catch (_: SecurityException) {
            // Already gone (folder deleted, app data restored).
        }
    }

    suspend fun runIfDue() {
        val s = settings.current()
        if (s.autoBackupFolder.isEmpty()) return
        val last = s.autoBackupLastAt.takeIf { it > 0 }
            ?.let { LogicalDay.dateAt(LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault())) }
        // After a failure the next night tries again, whatever the interval.
        if (s.autoBackupFailed || AutoBackupPlan.isDue(last, LogicalDay.today(), s.autoBackupDays)) runNow()
    }

    /** Writes a backup now. Returns false (and records it for the settings screen) when the folder cannot be used. */
    suspend fun runNow(): Boolean = mutex.withLock {
        val s = settings.current()
        if (s.autoBackupFolder.isEmpty()) return false
        val ok = try {
            withContext(Dispatchers.IO) {
                val folder = BackupFolder(context, s.autoBackupFolder.toUri())
                if (!folder.isAccessible()) throw BackupIoException("Access to the folder was lost.")
                folder.write(AutoBackupPlan.fileName(LogicalDay.today(), s.autoBackupKeep), service.encodeCurrent())
                folder.deleteExpired(s.autoBackupKeep)
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Storage providers throw all kinds of exceptions; every one of them means "no backup was made".
            Log.w(TAG, "Automatic backup failed", e)
            false
        }
        settings.setAutoBackupResult(if (ok) System.currentTimeMillis() else null)
        ok
    }

    private companion object {
        const val TAG = "TaskfernBackup"
        const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}

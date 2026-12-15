package com.riyadmondol2006.taskfern.automation

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.riyadmondol2006.taskfern.data.prefs.SettingsRepository
import com.riyadmondol2006.taskfern.data.repo.TaskDrafts
import com.riyadmondol2006.taskfern.data.repo.TaskRepository
import com.riyadmondol2006.taskfern.domain.LogicalDay
import com.riyadmondol2006.taskfern.domain.QuickAddLines
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDate

/** The secret other apps must send along. Generated here, so it is never a guessable word. */
object AutomationCode {
    /** No look-alikes (0/o, 1/l/i), so it can be typed from the screen into another device. */
    private const val LETTERS = "abcdefghjkmnpqrstuvwxyz"
    private const val ALPHABET = LETTERS + "23456789"
    const val LENGTH = 20

    /** Starts with a letter: automation apps like to turn digits-only values into numbers. */
    fun generate(random: SecureRandom = SecureRandom()): String = buildString {
        append(LETTERS[random.nextInt(LETTERS.length)])
        repeat(LENGTH - 1) { append(ALPHABET[random.nextInt(ALPHABET.length)]) }
    }

    /** Compares without revealing through timing how much of the code was right. An empty code never matches. */
    fun matches(expected: String, given: String?): Boolean =
        expected.isNotEmpty() && given != null &&
            MessageDigest.isEqual(expected.toByteArray(Charsets.UTF_8), given.trim().toByteArray(Charsets.UTF_8))
}

/** Turns an automation request into a task, the same way Quick Add would. Holds no Android state, so it is testable. */
class AddTaskIntake(
    private val tasks: TaskRepository,
    private val settings: SettingsRepository,
    private val today: () -> LocalDate = { LogicalDay.today() },
) {
    sealed interface Outcome {
        data class Added(val taskId: Long) : Outcome
        data object Off : Outcome
        data object WrongCode : Outcome
        data object NoText : Outcome
    }

    suspend fun add(text: String?, code: String?): Outcome {
        val s = settings.current()
        if (!s.automationEnabled) return Outcome.Off
        if (!AutomationCode.matches(s.automationCode, code)) return Outcome.WrongCode
        val line = text.orEmpty().replace(Regex("\\s+"), " ").trim().take(QuickAddLines.MAX_LINE_LENGTH)
        val draft = TaskDrafts.fromText(line, today(), s.weekStartsMonday, s.autoReminder)
        if (draft.title.isEmpty()) return Outcome.NoText
        return Outcome.Added(tasks.create(draft))
    }
}

/** Switches the manifest receiver itself on and off, so Android delivers nothing while automation is off. */
object AutomationSwitch {
    private fun component(context: Context) = ComponentName(context, AddTaskReceiver::class.java)

    fun apply(context: Context, enabled: Boolean) {
        val state = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        val pm = context.packageManager
        if (pm.getComponentEnabledSetting(component(context)) != state) {
            pm.setComponentEnabledSetting(component(context), state, PackageManager.DONT_KILL_APP)
        }
    }
}

package com.riyadmondol2006.taskfern.ui.common

import com.riyadmondol2006.taskfern.domain.LogicalDay
import com.riyadmondol2006.taskfern.domain.PlanPeriods
import android.content.Context
import android.text.format.DateFormat
import com.riyadmondol2006.taskfern.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The locale of the current configuration, observed by Compose so text updates when the language changes. */
@androidx.compose.runtime.Composable
fun currentLocale(): Locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]

/** Locale-aware, human date and time labels ("Today", "Tomorrow 9:00", "Fri 14 Nov"). */
object Formatters {

    fun time(context: Context, time: LocalTime): String {
        val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
        return time.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }

    fun minutesOfDay(context: Context, minutes: Int): String = time(context, LocalTime.of(minutes / 60 % 24, minutes % 60))

    /** "Today", "Tomorrow", "Yesterday", weekday within the next 6 days, else a short date. */
    fun relativeDay(context: Context, date: LocalDate, today: LocalDate = LogicalDay.today()): String {
        val days = ChronoUnit.DAYS.between(today, date)
        return when {
            days == 0L -> context.getString(R.string.today)
            days == 1L -> context.getString(R.string.tomorrow)
            days == -1L -> context.getString(R.string.yesterday)
            days in 2..6 -> date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
            else -> shortDate(date, today)
        }
    }

    fun shortDate(date: LocalDate, today: LocalDate = LogicalDay.today()): String {
        val skeleton = if (date.year == today.year) "EEE d MMM" else "d MMM yyyy"
        val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton)
        return date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }

    fun longDate(date: LocalDate): String {
        val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEE d MMMM")
        return date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }

    fun monthYear(date: LocalDate): String {
        val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMM yyyy")
        return date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }

    fun mediumDate(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

    fun dueLabel(context: Context, date: LocalDate, time: LocalTime?, today: LocalDate = LogicalDay.today()): String {
        val day = relativeDay(context, date, today)
        return if (time == null) day else "$day ${time(context, time)}"
    }

    /** "This week", "Next month", "Week of 3 Nov", "November 2027", "2028" for a plan whose period ends on [end]. */
    fun planLabel(context: Context, scope: Int, end: LocalDate, today: LocalDate = LogicalDay.today()): String {
        val l = PlanPeriods.label(scope, end, today)
        return when (scope) {
            com.riyadmondol2006.taskfern.data.db.DueScope.WEEK -> when (l.relative) {
                PlanPeriods.Relative.THIS -> context.getString(R.string.plan_this_week)
                PlanPeriods.Relative.NEXT -> context.getString(R.string.plan_next_week)
                PlanPeriods.Relative.OTHER -> context.getString(R.string.plan_week_of, shortDate(l.start, today))
            }
            com.riyadmondol2006.taskfern.data.db.DueScope.MONTH -> when (l.relative) {
                PlanPeriods.Relative.THIS -> context.getString(R.string.plan_this_month)
                PlanPeriods.Relative.NEXT -> context.getString(R.string.plan_next_month)
                PlanPeriods.Relative.OTHER -> {
                    val skeleton = if (end.year == today.year) "MMMM" else "MMMM yyyy"
                    end.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton), Locale.getDefault()))
                }
            }
            else -> when (l.relative) {
                PlanPeriods.Relative.THIS -> context.getString(R.string.plan_this_year)
                PlanPeriods.Relative.NEXT -> context.getString(R.string.plan_next_year)
                PlanPeriods.Relative.OTHER -> end.year.toString()
            }
        }
    }

    /** Due label for a task: a plan's period, or the day and time. */
    fun taskDueLabel(context: Context, scope: Int, date: LocalDate, time: LocalTime?, today: LocalDate = LogicalDay.today()): String =
        if (scope != com.riyadmondol2006.taskfern.data.db.DueScope.DAY) planLabel(context, scope, date, today) else dueLabel(context, date, time, today)

    /** "15 min", "1 hour", "3 hours": short enough for a button. */
    fun shortDuration(context: Context, minutes: Int): String =
        if (minutes >= 60 && minutes % 60 == 0) context.resources.getQuantityString(R.plurals.duration_hours, minutes / 60, minutes / 60)
        else context.resources.getQuantityString(R.plurals.duration_minutes, minutes, minutes)

    /** "10 min before", "1 hour before", "1 day before", "At due time". */
    fun reminderOffset(context: Context, minutes: Int): String = when {
        minutes == 0 -> context.getString(R.string.reminder_at_due)
        minutes % (24 * 60) == 0 -> context.resources.getQuantityString(R.plurals.reminder_days_before, minutes / 1440, minutes / 1440)
        minutes % 60 == 0 -> context.resources.getQuantityString(R.plurals.reminder_hours_before, minutes / 60, minutes / 60)
        else -> context.resources.getQuantityString(R.plurals.reminder_minutes_before, minutes, minutes)
    }

    fun money(cents: Long, symbol: String): String {
        val sign = if (cents < 0) "-" else ""
        // Work on the magnitude as an unsigned decimal string so even Long.MIN_VALUE formats correctly.
        val digits = (if (cents < 0) (-(cents + 1)).toULong() + 1u else cents.toULong()).toString().padStart(3, '0')
        val amount = digits.dropLast(2) + "." + digits.takeLast(2)
        return "$sign$symbol$amount"
    }
}

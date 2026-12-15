package com.riyadmondol2006.taskfern.ui.alert

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.riyadmondol2006.taskfern.data.db.TaskRow
import com.riyadmondol2006.taskfern.data.prefs.TaskSort
import com.riyadmondol2006.taskfern.data.repo.TaskRepository
import com.riyadmondol2006.taskfern.domain.LogicalDay
import com.riyadmondol2006.taskfern.ui.tasks.TaskActionsViewModel
import com.riyadmondol2006.taskfern.ui.tasks.TaskFilters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Today's open tasks in one short list, with the ones whose reminder just went off kept apart on top. */
data class TodayListState(
    val loaded: Boolean = false,
    /** Tasks whose reminder opened the screen and that were not dealt with yet. */
    val ringing: List<TaskRow> = emptyList(),
    /** Overdue and due today, without [ringing]. */
    val rest: List<TaskRow> = emptyList(),
) {
    val isEmpty: Boolean get() = ringing.isEmpty() && rest.isEmpty()
    /** What "Start now" begins with. */
    val next: TaskRow? get() = ringing.firstOrNull() ?: rest.firstOrNull()
}

/** Behind the full-screen reminder and the edge-dock panel. */
class TodayListViewModel(
    tasks: TaskRepository,
    private val appScope: CoroutineScope,
    private val saved: SavedStateHandle,
    /** Tasks whose reminder just went off; empty for the dock panel, which only lists the day. */
    private val recentReminders: () -> List<Long> = { emptyList() },
) : TaskActionsViewModel(tasks) {
    private val day = MutableStateFlow(LogicalDay.today())
    private val ringingIds = saved.getStateFlow(KEY_RINGING, longArrayOf())

    val state: StateFlow<TodayListState> = combine(
        ringingIds, day.flatMapLatest { tasks.observeDueOnOrBefore(it) }, tasks.observeOpenRows(),
    ) { ids, due, open ->
        // A reminder can be for a later day ("1 day before"), so ringing tasks come from all open ones.
        val ringing = ids.toList().mapNotNull { id -> open.firstOrNull { it.task.id == id } }
        TodayListState(true, ringing, TaskFilters.sort(due.filter { it.task.id !in ids }, TaskSort.SMART))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayListState())

    init {
        // Android opens the screen for one reminder only. Others of the same minute, or one that goes off while the
        // screen is already open, only post their notification and move their next alarm, which shows up here.
        viewModelScope.launch {
            tasks.observeOpenRows().collectLatest {
                delay(NOTIFICATION_SETTLES_MS)
                recentReminders().forEach(::ring)
            }
        }
    }

    fun refreshDay() {
        day.value = LogicalDay.today()
    }

    /** The reminder for [taskId] went off; a second one joins the first instead of replacing it. */
    fun ring(taskId: Long) {
        if (taskId !in ringingIds.value) saved[KEY_RINGING] = ringingIds.value + taskId
    }

    /** Dealt with: the task leaves the top section (a repeating one is open again for its next day). */
    fun settle(taskId: Long) {
        saved[KEY_RINGING] = ringingIds.value.filter { it != taskId }.toLongArray()
    }

    /** Puts every ringing reminder off. Runs in the app scope because the screen closes right after. */
    fun snoozeRinging(minutes: Int): List<Long> {
        val ids = state.value.ringing.map { it.task.id }
        val until = System.currentTimeMillis() + minutes * 60_000L
        appScope.launch { ids.forEach { tasks.snooze(it, until) } }
        return ids
    }

    private companion object {
        const val KEY_RINGING = "ringing"

        /** A notification becomes visible to (or leaves) the list of active ones a moment after it was posted. */
        const val NOTIFICATION_SETTLES_MS = 300L
    }
}

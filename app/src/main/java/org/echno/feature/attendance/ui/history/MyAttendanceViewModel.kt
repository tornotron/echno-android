package org.echno.feature.attendance.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.ui.Stat
import org.echno.core.ui.after
import org.echno.feature.attendance.data.AttendanceRepository
import org.echno.feature.attendance.domain.CalendarDay
import org.echno.feature.attendance.domain.MonthSummary
import org.echno.feature.people.data.PeopleRepository

/**
 * The user's month: each day's state ([days]) and the month in figures ([summary]), each loading on its
 * own. [problem] when it isn't known who the user is, so there is nothing to load. [thisMonth] is as far
 * forward as the month can go.
 */
data class MyAttendanceUiState(
    val month: YearMonth,
    val thisMonth: YearMonth,
    val days: Stat<List<CalendarDay>> = Stat.Loading,
    val summary: Stat<MonthSummary> = Stat.Loading,
    val problem: AppError? = null,
    val noEmployee: Boolean = false
) {
    val canGoForward: Boolean get() = month < thisMonth
}

/** Loads the user's month, and moves a month back or forward (never past this one). */
@HiltViewModel
class MyAttendanceViewModel @Inject constructor(
    private val repository: AttendanceRepository,
    private val people: PeopleRepository,
    clock: Clock
) : ViewModel() {
    private val thisMonth = YearMonth.now(clock.withZone(ZoneId.systemDefault()))
    private val _uiState = MutableStateFlow(MyAttendanceUiState(month = thisMonth, thisMonth = thisMonth))
    val uiState: StateFlow<MyAttendanceUiState> = _uiState.asStateFlow()

    private var employeeId: Long? = null
    private var job: Job? = null

    init {
        load()
    }

    fun retry() = load()

    fun previousMonth() = show(_uiState.value.month.minusMonths(1))

    fun nextMonth() {
        if (_uiState.value.canGoForward) show(_uiState.value.month.plusMonths(1))
    }

    /** Back from a correction request: the month is read again, so the day shows it pending. */
    fun reload() {
        if (employeeId != null && job?.isActive != true) show(_uiState.value.month)
    }

    private fun show(month: YearMonth) {
        _uiState.update { it.copy(month = month, days = Stat.Loading, summary = Stat.Loading) }
        load()
    }

    private fun load() {
        job?.cancel()
        _uiState.update { it.copy(problem = null, days = Stat.Loading, summary = Stat.Loading) }
        job =
            viewModelScope.launch {
                val id =
                    employeeId ?: when (val access = people.getAccess()) {
                        is ApiResult.Failure -> {
                            _uiState.update { it.copy(problem = access.error) }
                            return@launch
                        }
                        is ApiResult.Success -> access.data.employeeId
                    }
                if (id == null) {
                    _uiState.update { it.copy(noEmployee = true) }
                    return@launch
                }
                employeeId = id
                val month = _uiState.value.month
                launch {
                    val result = repository.getSummary(id, month.year, month.monthValue)
                    _uiState.update { if (it.month != month) it else it.copy(summary = it.summary.after(result, keep = false)) }
                }
                val result = repository.getCalendar(id, month.year, month.monthValue)
                _uiState.update { if (it.month != month) it else it.copy(days = it.days.after(result, keep = false)) }
            }
    }
}

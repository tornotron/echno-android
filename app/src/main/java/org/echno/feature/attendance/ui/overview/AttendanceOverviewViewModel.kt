package org.echno.feature.attendance.ui.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.echno.core.network.ApiResult
import org.echno.core.ui.Stat
import org.echno.core.ui.after
import org.echno.feature.attendance.data.AttendanceRepository
import org.echno.feature.attendance.domain.AttendanceDay
import org.echno.feature.people.data.PeopleRepository
import org.echno.feature.people.domain.PeopleAccess

/**
 * The Attendance section: who the user is ([access]), their day so far at each project ([today], empty when
 * they haven't checked in; [Stat.NoAccess] with no employee record), and how many off-site days wait on
 * them ([offSiteWaiting]).
 */
data class AttendanceOverviewUiState(
    val date: LocalDate,
    val access: Stat<PeopleAccess> = Stat.Loading,
    val today: Stat<List<AttendanceDay>> = Stat.Loading,
    val offSiteWaiting: Stat<Long> = Stat.Loading
)

/**
 * Loads the Attendance section. It stays on the stack while Mark Attendance opens on top, so [reload] runs
 * each time it comes back into view, keeping what is shown until the new figures arrive.
 */
@HiltViewModel
class AttendanceOverviewViewModel @Inject constructor(
    private val repository: AttendanceRepository,
    private val people: PeopleRepository,
    clock: Clock
) : ViewModel() {
    private val date = LocalDate.now(clock.withZone(ZoneId.systemDefault()))
    private val _uiState = MutableStateFlow(AttendanceOverviewUiState(date))
    val uiState: StateFlow<AttendanceOverviewUiState> = _uiState.asStateFlow()

    private var job: Job? = null
    private var loaded = false

    init {
        load(keep = false)
    }

    fun retry() = load(keep = false)

    /** Back in view: reload quietly. Skipped the first time, which [init] already loads. */
    fun reload() {
        if (!loaded || job?.isActive == true) return
        load(keep = true)
    }

    private fun load(keep: Boolean) {
        job?.cancel()
        if (!keep) _uiState.value = AttendanceOverviewUiState(date)
        job =
            viewModelScope.launch {
                launch {
                    val result = repository.getOffSiteCount()
                    _uiState.update { it.copy(offSiteWaiting = it.offSiteWaiting.after(result, keep)) }
                }
                val access = people.getAccess()
                _uiState.update { it.copy(access = it.access.after(access, keep)) }
                val employeeId = (access as? ApiResult.Success)?.data?.employeeId
                when {
                    access is ApiResult.Failure -> _uiState.update { it.copy(today = it.today.after(access, keep)) }
                    employeeId == null -> _uiState.update { it.copy(today = Stat.NoAccess) }
                    else -> {
                        val result = repository.getDays(employeeId, date, date)
                        _uiState.update { it.copy(today = it.today.after(result, keep)) }
                    }
                }
                loaded = true
            }
    }
}

package org.echno.feature.attendance.ui.team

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
import org.echno.feature.attendance.ui.mark.ProjectOption
import org.echno.feature.project.data.ProjectRepository

/**
 * A project's day: the projects to choose from, the one chosen, the date (today or before), and everyone's
 * attendance there that day ([days]), a page at a time.
 */
data class TeamAttendanceUiState(
    val today: LocalDate,
    val date: LocalDate,
    val projects: Stat<List<ProjectOption>> = Stat.Loading,
    val projectId: Long? = null,
    val days: Stat<List<AttendanceDay>> = Stat.Loading,
    val canLoadMore: Boolean = false,
    val loadingMore: Boolean = false
) {
    val canGoForward: Boolean get() = date.isBefore(today)
}

/** Loads a project's day, by employee name; another project or date starts the list over. */
@HiltViewModel
class TeamAttendanceViewModel @Inject constructor(
    private val repository: AttendanceRepository,
    private val projects: ProjectRepository,
    clock: Clock
) : ViewModel() {
    private val today = LocalDate.now(clock.withZone(ZoneId.systemDefault()))
    private val _uiState = MutableStateFlow(TeamAttendanceUiState(today = today, date = today))
    val uiState: StateFlow<TeamAttendanceUiState> = _uiState.asStateFlow()

    private var nextPage = 0
    private var job: Job? = null

    init {
        loadProjects()
    }

    fun retry() = if (_uiState.value.projects is Stat.Ready) loadDay() else loadProjects()

    fun selectProject(projectId: Long) {
        if (projectId == _uiState.value.projectId) return
        _uiState.update { it.copy(projectId = projectId) }
        loadDay()
    }

    fun previousDay() = setDate(_uiState.value.date.minusDays(1))

    fun nextDay() {
        if (_uiState.value.canGoForward) setDate(_uiState.value.date.plusDays(1))
    }

    fun loadMore() {
        val state = _uiState.value
        val shown = (state.days as? Stat.Ready)?.value ?: return
        val projectId = state.projectId ?: return
        if (!state.canLoadMore || state.loadingMore) return
        _uiState.update { it.copy(loadingMore = true) }
        job =
            viewModelScope.launch {
                val result = repository.getProjectDay(projectId, state.date, nextPage, PAGE_SIZE)
                _uiState.update { current ->
                    if (current.projectId != projectId || current.date != state.date) return@update current
                    when (result) {
                        is ApiResult.Success -> {
                            nextPage++
                            val known = shown.mapTo(HashSet()) { it.id }
                            current.copy(
                                days = Stat.Ready(shown + result.data.days.filterNot { it.id in known }),
                                canLoadMore = !result.data.isLast,
                                loadingMore = false
                            )
                        }
                        is ApiResult.Failure -> current.copy(loadingMore = false)
                    }
                }
            }
    }

    private fun setDate(date: LocalDate) {
        if (date.isAfter(today)) return
        _uiState.update { it.copy(date = date) }
        loadDay()
    }

    private fun loadProjects() {
        job?.cancel()
        _uiState.update { it.copy(projects = Stat.Loading) }
        job =
            viewModelScope.launch {
                val loaded: Stat<List<ProjectOption>> =
                    when (val result = projects.getProjects(page = 0, pageSize = PROJECT_PAGE)) {
                        is ApiResult.Success ->
                            Stat.Ready(result.data.projects.map { ProjectOption(it.id, it.name) }.sortedBy { it.name.lowercase() })
                        is ApiResult.Failure -> Stat.Loading.after(result, keep = false)
                    }
                val first = (loaded as? Stat.Ready)?.value?.firstOrNull()?.id
                _uiState.update { it.copy(projects = loaded, projectId = it.projectId ?: first) }
                if (_uiState.value.projectId != null) loadDay()
            }
    }

    private fun loadDay() {
        val state = _uiState.value
        val projectId = state.projectId ?: return
        job?.cancel()
        _uiState.update { it.copy(days = Stat.Loading, canLoadMore = false, loadingMore = false) }
        job =
            viewModelScope.launch {
                val result = repository.getProjectDay(projectId, state.date, page = 0, pageSize = PAGE_SIZE)
                _uiState.update { current ->
                    if (current.projectId != projectId || current.date != state.date) return@update current
                    when (result) {
                        is ApiResult.Success -> {
                            nextPage = 1
                            current.copy(days = Stat.Ready(result.data.days), canLoadMore = !result.data.isLast)
                        }
                        is ApiResult.Failure -> current.copy(days = Stat.Loading.after(result, keep = false))
                    }
                }
            }
    }

    companion object {
        const val PAGE_SIZE = 30
        const val PROJECT_PAGE = 200
    }
}

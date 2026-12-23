package org.echno.feature.people.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.network.map
import org.echno.core.ui.Stat
import org.echno.core.ui.after
import org.echno.feature.people.data.PeopleRepository
import org.echno.feature.people.domain.LeaveBalance
import org.echno.feature.people.domain.LeaveRequest
import org.echno.feature.people.domain.LeaveSource
import org.echno.feature.people.domain.PeopleAccess
import org.echno.feature.people.domain.PeopleDashboard

/** The leave requests the dashboard card shows, and whose they are. */
data class LeaveFeed(val source: LeaveSource, val requests: List<LeaveRequest>)

/**
 * Everything the People dashboard shows, each part loading, loaded, not for this user or failed on its
 * own. [access] says what the user may do (the Add Employee button) and who they are. [leaveBalances] is
 * [Stat.NoAccess] for someone with no employee record, so no balance. [refreshing] while a pull-to-refresh
 * runs; [refreshFailed] when a refresh couldn't reach everything, so some figures are the earlier ones.
 */
data class PeopleUiState(
    val dashboard: Stat<PeopleDashboard> = Stat.Loading,
    val access: Stat<PeopleAccess> = Stat.Loading,
    val leaveRequests: Stat<LeaveFeed> = Stat.Loading,
    val leaveBalances: Stat<List<LeaveBalance>> = Stat.Loading,
    val refreshing: Boolean = false,
    val refreshFailed: Boolean = false
)

/**
 * Loads the People dashboard: today's figures and, once it is known who the user is, the leave requests
 * that matter to them and their own balances, all at once and each on its own.
 *
 * The leave card follows the user's role: everyone's newest requests for those who read all leave;
 * otherwise those waiting for their decision, or their own when nothing waits.
 *
 * The screen stays on the back stack while the employee list and other sections open on top, so it
 * reloads quietly when it comes back into view after a minute ([refreshIfStale]), and on pull to refresh.
 */
@HiltViewModel
class PeopleViewModel @Inject constructor(private val repository: PeopleRepository, private val clock: Clock) : ViewModel() {
    private val _uiState = MutableStateFlow(PeopleUiState())
    val uiState: StateFlow<PeopleUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    /** When the last load finished, in epoch millis; null until the first one has. */
    private var loadedAt: Long? = null

    init {
        load(LoadKind.First)
    }

    /** Starts over, as on first opening: for an error card's Retry. */
    fun retry() = load(LoadKind.First)

    /** Pull to refresh: reloads everything, keeping the figures on screen until the new ones arrive. */
    fun refresh() = load(LoadKind.Pull)

    /** Reloads quietly when the figures are older than [STALE_AFTER_MS]; the screen calls it each time it comes into view. */
    fun refreshIfStale() {
        val at = loadedAt ?: return
        if (loadJob?.isActive == true || clock.millis() - at < STALE_AFTER_MS) return
        load(LoadKind.Quiet)
    }

    private fun load(kind: LoadKind) {
        loadJob?.cancel()
        val keep = kind != LoadKind.First
        _uiState.update {
            if (keep) it.copy(refreshing = kind == LoadKind.Pull, refreshFailed = false) else PeopleUiState()
        }
        loadJob =
            viewModelScope.launch {
                // Only touched on the main thread: every child below resumes there.
                var failed = false

                // Notes a failure (other than "not for you") on the way, for the refresh notice.
                fun <T> Stat<T>.afterLoad(result: ApiResult<T>): Stat<T> {
                    if (result is ApiResult.Failure && result.error !is AppError.Forbidden) failed = true
                    return after(result, keep)
                }

                coroutineScope {
                    launch {
                        val result = repository.getDashboard()
                        _uiState.update { it.copy(dashboard = it.dashboard.afterLoad(result)) }
                    }
                    launch {
                        val result = repository.getAccess()
                        _uiState.update { it.copy(access = it.access.afterLoad(result)) }
                        when (result) {
                            // Without knowing who the user is, there is no telling whose leave to show.
                            is ApiResult.Failure ->
                                _uiState.update {
                                    it.copy(
                                        leaveRequests = it.leaveRequests.after(result, keep),
                                        leaveBalances = it.leaveBalances.after(result, keep)
                                    )
                                }
                            is ApiResult.Success -> {
                                val access = result.data
                                launch {
                                    val feed = fetchLeaveFeed(access)
                                    _uiState.update { it.copy(leaveRequests = it.leaveRequests.afterLoad(feed)) }
                                }
                                launch {
                                    val employeeId = access.employeeId
                                    if (employeeId == null) {
                                        _uiState.update { it.copy(leaveBalances = Stat.NoAccess) }
                                    } else {
                                        val balances = repository.getLeaveBalances(employeeId, LocalDate.now(localClock()).year)
                                        _uiState.update { it.copy(leaveBalances = it.leaveBalances.afterLoad(balances)) }
                                    }
                                }
                            }
                        }
                    }
                }
                loadedAt = clock.millis()
                _uiState.update { it.copy(refreshing = false, refreshFailed = keep && failed) }
            }
    }

    /**
     * Everyone's newest requests for a role that reads all leave. Otherwise those waiting for the user's
     * decision, or, when none wait, the user's own.
     */
    private suspend fun fetchLeaveFeed(access: PeopleAccess): ApiResult<LeaveFeed> {
        val organizationId = access.organizationId
        if (access.canReadAllLeave && organizationId != null) {
            val source = LeaveSource.Organization(organizationId)
            return repository.getLeaveRequests(source, page = 0, pageSize = CARD_ROWS).map { LeaveFeed(source, it.requests) }
        }
        val awaiting = repository.getLeaveRequests(LeaveSource.AwaitingMe, page = 0, pageSize = CARD_ROWS)
        val employeeId = access.employeeId
        if (employeeId == null || (awaiting is ApiResult.Success && awaiting.data.requests.isNotEmpty())) {
            return awaiting.map { LeaveFeed(LeaveSource.AwaitingMe, it.requests) }
        }
        val source = LeaveSource.Mine(employeeId)
        return repository.getLeaveRequests(source, page = 0, pageSize = CARD_ROWS).map { LeaveFeed(source, it.requests) }
    }

    /** The injected clock is UTC; the leave year follows the device's time zone. */
    private fun localClock(): Clock = clock.withZone(ZoneId.systemDefault())

    private enum class LoadKind {
        /** Opening, or Retry: everything shows as loading. */
        First,

        /** Pull to refresh: the spinner shows, the figures stay until replaced. */
        Pull,

        /** Back in view after a while: no spinner, the figures stay until replaced. */
        Quiet
    }

    companion object {
        /** Figures older than this are reloaded when the dashboard comes back into view. */
        const val STALE_AFTER_MS = 60_000L

        /** How many leave requests the dashboard card lists. */
        const val CARD_ROWS = 3
    }
}

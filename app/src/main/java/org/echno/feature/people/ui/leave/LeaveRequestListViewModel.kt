package org.echno.feature.people.ui.leave

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.feature.people.data.PeopleRepository
import org.echno.feature.people.domain.LeaveRequest
import org.echno.feature.people.domain.LeaveSource
import org.echno.feature.people.domain.PeopleAccess

/** The lists of leave requests the user can switch between. */
enum class LeaveTab {
    /** Everyone's in the organization: for a role that reads all leave. */
    Everyone,

    /** Waiting for the user's decision. */
    AwaitingMe,

    /** The user's own: for someone with an employee record. */
    Mine
}

/** What the chosen list shows. */
sealed interface LeaveListResults {
    data object Loading : LeaveListResults

    /** 403: leave isn't part of the user's role. */
    data object NoAccess : LeaveListResults

    /** Nothing could be loaded: who the user is, or the first page. */
    data class Error(val error: AppError) : LeaveListResults

    /**
     * The requests loaded so far, newest first. [canLoadMore] while there are further pages; [loadingMore]
     * while the next is on its way, [loadMoreError] when it failed. [refreshing] during a pull to refresh.
     */
    data class Loaded(
        val requests: List<LeaveRequest>,
        val canLoadMore: Boolean,
        val loadingMore: Boolean = false,
        val loadMoreError: AppError? = null,
        val refreshing: Boolean = false
    ) : LeaveListResults
}

/** The lists the user may see ([tabs], empty until known), the one chosen, and what it shows. */
data class LeaveListUiState(
    val tabs: List<LeaveTab> = emptyList(),
    val tab: LeaveTab? = null,
    val results: LeaveListResults = LeaveListResults.Loading
)

/**
 * The Leaves section: first who the user is and what they may see, then the chosen list a page at a time.
 * A role that reads all leave starts on everyone's; anyone else on those waiting for their decision, moving
 * to their own when nothing waits, as the dashboard card does, unless they chose a list themselves.
 */
@HiltViewModel
class LeaveRequestListViewModel @Inject constructor(private val repository: PeopleRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(LeaveListUiState())
    val uiState: StateFlow<LeaveListUiState> = _uiState.asStateFlow()

    private var access: PeopleAccess? = null
    private var tabChosen = false
    private var nextPage = 0
    private var job: Job? = null

    init {
        loadAccess()
    }

    fun retry() {
        if (access == null) loadAccess() else loadFirstPage(keepShown = false)
    }

    fun selectTab(tab: LeaveTab) {
        val state = _uiState.value
        if (tab == state.tab || tab !in state.tabs) return
        tabChosen = true
        _uiState.update { it.copy(tab = tab) }
        loadFirstPage(keepShown = false)
    }

    /** Pull to refresh: the first page again, keeping the list on screen until it arrives. */
    fun refresh() {
        val results = _uiState.value.results as? LeaveListResults.Loaded ?: return
        if (results.refreshing) return
        _uiState.update { it.copy(results = results.copy(refreshing = true, loadingMore = false, loadMoreError = null)) }
        loadFirstPage(keepShown = true)
    }

    /** Loads the next page, unless one is already loading or there is none. Also retries a failed one. */
    fun loadMore() {
        val state = _uiState.value
        val results = state.results as? LeaveListResults.Loaded ?: return
        val source = state.tab?.let { sourceFor(it) } ?: return
        if (!results.canLoadMore || results.loadingMore || results.refreshing) return
        _uiState.update { it.copy(results = results.copy(loadingMore = true, loadMoreError = null)) }
        job =
            viewModelScope.launch {
                val result = repository.getLeaveRequests(source, nextPage, PAGE_SIZE)
                _uiState.update { current ->
                    val shown = current.results as? LeaveListResults.Loaded ?: return@update current
                    when (result) {
                        is ApiResult.Success -> {
                            nextPage++
                            // A request raised since the last page shifts the rest along, so a page can repeat one already shown.
                            val known = shown.requests.mapTo(HashSet()) { it.id }
                            current.copy(
                                results =
                                shown.copy(
                                    requests = shown.requests + result.data.requests.filterNot { it.id in known },
                                    canLoadMore = !result.data.isLast,
                                    loadingMore = false
                                )
                            )
                        }
                        is ApiResult.Failure -> current.copy(results = shown.copy(loadingMore = false, loadMoreError = result.error))
                    }
                }
            }
    }

    private fun loadAccess() {
        job?.cancel()
        _uiState.update { it.copy(results = LeaveListResults.Loading) }
        job =
            viewModelScope.launch {
                when (val result = repository.getAccess()) {
                    is ApiResult.Failure -> _uiState.update { it.copy(results = failure(result.error)) }
                    is ApiResult.Success -> {
                        val known = result.data
                        access = known
                        val tabs =
                            buildList {
                                if (known.canReadAllLeave && known.organizationId != null) add(LeaveTab.Everyone)
                                add(LeaveTab.AwaitingMe)
                                if (known.employeeId != null) add(LeaveTab.Mine)
                            }
                        _uiState.update { it.copy(tabs = tabs, tab = tabs.first()) }
                        loadFirstPage(keepShown = false)
                    }
                }
            }
    }

    /**
     * Starts the chosen list over. [keepShown] for a refresh: the list stays until the new one arrives, and
     * stays if that fails.
     */
    private fun loadFirstPage(keepShown: Boolean) {
        val tab = _uiState.value.tab ?: return
        val source = sourceFor(tab) ?: return
        job?.cancel()
        if (!keepShown) _uiState.update { it.copy(results = LeaveListResults.Loading) }
        job =
            viewModelScope.launch {
                val result = repository.getLeaveRequests(source, page = 0, pageSize = PAGE_SIZE)
                // Nothing waits for this user's decision: their own requests say more, unless they asked for these.
                if (result is ApiResult.Success &&
                    result.data.requests.isEmpty() &&
                    tab == LeaveTab.AwaitingMe &&
                    !tabChosen &&
                    LeaveTab.Mine in _uiState.value.tabs
                ) {
                    tabChosen = true
                    _uiState.update { it.copy(tab = LeaveTab.Mine) }
                    loadFirstPage(keepShown = false)
                    return@launch
                }
                _uiState.update { current ->
                    val results =
                        when (result) {
                            is ApiResult.Success -> {
                                nextPage = 1
                                LeaveListResults.Loaded(result.data.requests, canLoadMore = !result.data.isLast)
                            }
                            is ApiResult.Failure ->
                                if (keepShown && result.error !is AppError.Forbidden && current.results is LeaveListResults.Loaded) {
                                    current.results.copy(refreshing = false)
                                } else {
                                    failure(result.error)
                                }
                        }
                    current.copy(results = results)
                }
            }
    }

    private fun sourceFor(tab: LeaveTab): LeaveSource? {
        val known = access ?: return null
        return when (tab) {
            LeaveTab.Everyone -> known.organizationId?.let { LeaveSource.Organization(it) }
            LeaveTab.AwaitingMe -> LeaveSource.AwaitingMe
            LeaveTab.Mine -> known.employeeId?.let { LeaveSource.Mine(it) }
        }
    }

    private fun failure(error: AppError): LeaveListResults =
        if (error is AppError.Forbidden) LeaveListResults.NoAccess else LeaveListResults.Error(error)

    companion object {
        const val PAGE_SIZE = 20
    }
}

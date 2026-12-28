package org.echno.feature.people.ui.employees

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.feature.people.data.PeopleRepository
import org.echno.feature.people.domain.Employee
import org.echno.feature.people.domain.EmployeeStatus

/** What the directory shows under its search and filters. */
sealed interface EmployeeResults {
    data object Loading : EmployeeResults

    /** 403: the user's role doesn't cover the organization's directory. */
    data object NoAccess : EmployeeResults

    /** The first page failed, so there is nothing to show. */
    data class Error(val error: AppError) : EmployeeResults

    /**
     * The employees loaded so far; [totalCount] match the search and filter on the server. [canLoadMore]
     * while there are further pages; [loadingMore] while the next is on its way, [loadMoreError] when it
     * failed (the list stays, with a way to retry). [refreshing] during a pull to refresh.
     */
    data class Loaded(
        val employees: List<Employee>,
        val totalCount: Long,
        val canLoadMore: Boolean,
        val loadingMore: Boolean = false,
        val loadMoreError: AppError? = null,
        val refreshing: Boolean = false
    ) : EmployeeResults
}

/**
 * The directory: what is typed in the search, the status chosen (null for every status), and the results.
 * [canInvite] offers the invitations; false until the user's access is known.
 */
data class EmployeeListUiState(
    val query: String = "",
    val status: EmployeeStatus? = null,
    val canInvite: Boolean = false,
    val results: EmployeeResults = EmployeeResults.Loading
)

/**
 * The organization's employees by name, a page at a time, the next page as the list nears its end. Typing
 * searches by name once the user pauses; choosing a status filters at once. Either starts the list over.
 */
@HiltViewModel
class EmployeeListViewModel @Inject constructor(private val repository: PeopleRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(EmployeeListUiState())
    val uiState: StateFlow<EmployeeListUiState> = _uiState.asStateFlow()

    private var nextPage = 0
    private var job: Job? = null

    init {
        loadFirstPage(delayFirst = false)
        viewModelScope.launch {
            val access = repository.getAccess()
            if (access is ApiResult.Success) _uiState.update { it.copy(canInvite = access.data.canInvite) }
        }
    }

    fun setQuery(query: String) {
        if (query == _uiState.value.query) return
        val searchChanged = query.trim() != _uiState.value.query.trim()
        _uiState.update { it.copy(query = query) }
        // Spaces typed or removed at the ends don't change the search.
        if (searchChanged) loadFirstPage(delayFirst = true)
    }

    fun setStatus(status: EmployeeStatus?) {
        if (status == _uiState.value.status) return
        _uiState.update { it.copy(status = status) }
        loadFirstPage(delayFirst = false)
    }

    fun retry() = loadFirstPage(delayFirst = false)

    /** Pull to refresh: the first page again, keeping the list on screen until it arrives. */
    fun refresh() {
        val results = _uiState.value.results as? EmployeeResults.Loaded ?: return
        if (results.refreshing) return
        _uiState.update { it.copy(results = results.copy(refreshing = true, loadingMore = false, loadMoreError = null)) }
        loadFirstPage(delayFirst = false, keepShown = true)
    }

    /** Loads the next page, unless one is already loading or there is none. Also retries a failed one. */
    fun loadMore() {
        val state = _uiState.value
        val results = state.results as? EmployeeResults.Loaded ?: return
        if (!results.canLoadMore || results.loadingMore || results.refreshing) return
        _uiState.update { it.copy(results = results.copy(loadingMore = true, loadMoreError = null)) }
        job =
            viewModelScope.launch {
                val result = repository.getEmployees(nextPage, PAGE_SIZE, state.query, state.status)
                _uiState.update { current ->
                    val shown = current.results as? EmployeeResults.Loaded ?: return@update current
                    when (result) {
                        is ApiResult.Success -> {
                            nextPage++
                            // Someone added since the last page shifts the rest along, so a page can repeat one already shown.
                            val known = shown.employees.mapTo(HashSet()) { it.id }
                            current.copy(
                                results =
                                shown.copy(
                                    employees = shown.employees + result.data.employees.filterNot { it.id in known },
                                    totalCount = result.data.totalCount,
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

    /**
     * Starts the list over for the current search and status. [delayFirst] while typing, so a search goes out
     * only once the user pauses. [keepShown] for a refresh: the list stays until the new one arrives, and stays
     * if that fails.
     */
    private fun loadFirstPage(delayFirst: Boolean, keepShown: Boolean = false) {
        job?.cancel()
        if (!keepShown) _uiState.update { it.copy(results = EmployeeResults.Loading) }
        job =
            viewModelScope.launch {
                if (delayFirst) delay(SEARCH_DELAY_MS)
                val state = _uiState.value
                val result = repository.getEmployees(page = 0, pageSize = PAGE_SIZE, search = state.query, status = state.status)
                _uiState.update { current ->
                    val results =
                        when (result) {
                            is ApiResult.Success -> {
                                nextPage = 1
                                EmployeeResults.Loaded(result.data.employees, result.data.totalCount, canLoadMore = !result.data.isLast)
                            }
                            is ApiResult.Failure ->
                                when {
                                    result.error is AppError.Forbidden -> EmployeeResults.NoAccess
                                    keepShown && current.results is EmployeeResults.Loaded -> current.results.copy(refreshing = false)
                                    else -> EmployeeResults.Error(result.error)
                                }
                        }
                    current.copy(results = results)
                }
            }
    }

    companion object {
        const val PAGE_SIZE = 30

        /** How long typing has to pause before the search goes out. */
        const val SEARCH_DELAY_MS = 350L
    }
}

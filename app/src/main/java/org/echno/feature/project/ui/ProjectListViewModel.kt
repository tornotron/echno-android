package org.echno.feature.project.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.feature.project.data.ProjectRepository
import org.echno.feature.project.domain.Project
import org.echno.feature.project.domain.ProjectPage

sealed interface ProjectListUiState {
    data object Loading : ProjectListUiState

    /** The first page failed, so there is nothing to show. */
    data class Error(val error: AppError) : ProjectListUiState

    /**
     * The projects loaded so far. [canLoadMore] while the server has further pages; [loadingMore] while
     * the next one is on its way, and [loadMoreError] when it failed (the list stays, with a way to retry).
     * [updatesAvailable] when a check found the server's projects differ from these, so the user is asked
     * to refresh; [refreshing] while they are reloaded, and [refreshError] when that failed.
     */
    data class Loaded(
        val projects: List<Project>,
        val canLoadMore: Boolean,
        val loadingMore: Boolean = false,
        val loadMoreError: AppError? = null,
        val updatesAvailable: Boolean = false,
        val refreshing: Boolean = false,
        val refreshError: AppError? = null
    ) : ProjectListUiState
}

/**
 * Loads the selected organization's projects a page at a time, the next page when the list nears its end.
 * Switching organization goes back through the picker, which removes this screen, so a new ViewModel
 * loads the new organization's projects.
 *
 * The list is the root of the back stack, so this ViewModel lives as long as the app does. It doesn't follow
 * the server live: when the screen comes into view, and now and then while it stays there, [checkForUpdates]
 * quietly compares one of the pages already shown, and the number of projects. If they differ it tells the
 * user, who can [refresh] (or pull to refresh at any time).
 */
@HiltViewModel
class ProjectListViewModel @Inject constructor(private val repository: ProjectRepository, private val clock: Clock) : ViewModel() {
    private val _uiState = MutableStateFlow<ProjectListUiState>(ProjectListUiState.Loading)
    val uiState: StateFlow<ProjectListUiState> = _uiState.asStateFlow()

    private var nextPage = 0
    private var job: Job? = null
    private var checkJob: Job? = null

    /** When the shown projects were last known to match the server, in epoch millis. */
    private var lastSyncedAt = Long.MIN_VALUE

    /** How many projects the server had when the shown ones were loaded, or null when it didn't say. */
    private var knownTotal: Long? = null

    /** The page the next check compares. Each check takes the next one shown, so all get their turn. */
    private var pageToCheck = 0

    init {
        loadFirstPage()
    }

    fun retry() {
        _uiState.value = ProjectListUiState.Loading
        loadFirstPage()
    }

    /** Loads the next page, unless one is already loading or there is none. Also retries a failed one. */
    fun loadMore() {
        val state = _uiState.value as? ProjectListUiState.Loaded ?: return
        if (!state.canLoadMore || state.loadingMore || state.refreshing) return
        _uiState.value = state.copy(loadingMore = true, loadMoreError = null)
        job =
            viewModelScope.launch {
                val result = fetchNextNewPage(known = state.projects.mapTo(HashSet()) { it.id })
                _uiState.update { current ->
                    if (current !is ProjectListUiState.Loaded) return@update current
                    when (result) {
                        is ApiResult.Success -> {
                            // A project created since the last page shifts the rest along by one, so the
                            // new page can repeat the last project already shown.
                            val known = current.projects.mapTo(HashSet()) { it.id }
                            current.copy(
                                projects = current.projects + result.data.projects.filterNot { it.id in known },
                                canLoadMore = !result.data.isLast,
                                loadingMore = false
                            )
                        }
                        is ApiResult.Failure -> current.copy(loadingMore = false, loadMoreError = result.error)
                    }
                }
            }
    }

    /**
     * The next page that has a project not in [known]. Projects created meanwhile can shift so many along that
     * a whole page repeats what is shown; the list wouldn't change, so nothing would ask for the page after it.
     */
    private suspend fun fetchNextNewPage(known: Set<Long>): ApiResult<ProjectPage> {
        var pagesLeft = MAX_PAGES_AT_ONCE
        while (true) {
            val result = repository.getProjects(nextPage, PAGE_SIZE)
            if (result !is ApiResult.Success) return result
            nextPage++
            val page = result.data
            val onlyRepeats = page.projects.isNotEmpty() && page.projects.all { it.id in known }
            if (!onlyRepeats || page.isLast || --pagesLeft == 0) return result
        }
    }

    /**
     * Checks whether the projects changed since they were loaded. The screen calls this when it comes into
     * view and then every so often while it stays in view. Skipped when they were synced moments ago (the
     * first load, a rotation) or a change was already found. A failed check says nothing; the list stays as it is.
     *
     * A check costs one request however many pages are shown. The total tells of a project added or removed
     * anywhere at once; an edit is noticed when its page's turn comes.
     */
    fun checkForUpdates() {
        val state = _uiState.value as? ProjectListUiState.Loaded ?: return
        if (state.updatesAvailable || state.refreshing || state.loadingMore || checkJob?.isActive == true) return
        if (clock.millis() - lastSyncedAt < MIN_CHECK_INTERVAL_MS) return
        checkJob =
            viewModelScope.launch {
                val page = pageToCheck.takeIf { it < nextPage } ?: 0
                val result = repository.getProjects(page, PAGE_SIZE) as? ApiResult.Success ?: return@launch
                _uiState.update { current ->
                    // A page loaded or a refresh during the check makes its answer out of date.
                    if (current !is ProjectListUiState.Loaded || current.projects != state.projects || current.refreshing) {
                        return@update current
                    }
                    lastSyncedAt = clock.millis()
                    pageToCheck = page + 1
                    if (current.differsFrom(
                            result.data,
                            isLastShown = page == nextPage - 1
                        )
                    ) {
                        current.copy(updatesAvailable = true)
                    } else {
                        current
                    }
                }
            }
    }

    /** Whether [latest], one of the pages shown, says the server's projects aren't these any more. */
    private fun ProjectListUiState.Loaded.differsFrom(latest: ProjectPage, isLastShown: Boolean): Boolean {
        val shown = projects.associateBy { it.id }
        val expectedTotal = if (canLoadMore) knownTotal else projects.size.toLong()
        return latest.projects.any { it != shown[it.id] } ||
            (latest.totalCount != null && expectedTotal != null && latest.totalCount != expectedTotal) ||
            (isLastShown && latest.isLast == canLoadMore)
    }

    /** Reloads the pages shown so far, keeping the list on screen until the new one is in. */
    fun refresh() {
        val state = _uiState.value as? ProjectListUiState.Loaded ?: return
        if (state.refreshing) return
        job?.cancel()
        checkJob?.cancel()
        _uiState.value = state.copy(refreshing = true, refreshError = null, loadingMore = false, loadMoreError = null)
        job =
            viewModelScope.launch {
                val result = fetchShownPages()
                _uiState.update { current ->
                    if (current !is ProjectListUiState.Loaded) return@update current
                    when (result) {
                        is ApiResult.Success -> {
                            nextPage = result.data.pages
                            knownTotal = result.data.totalCount
                            pageToCheck = 0
                            lastSyncedAt = clock.millis()
                            ProjectListUiState.Loaded(result.data.projects, canLoadMore = !result.data.isLast)
                        }
                        is ApiResult.Failure -> current.copy(refreshing = false, refreshError = result.error)
                    }
                }
            }
    }

    private fun loadFirstPage() {
        job?.cancel()
        checkJob?.cancel()
        job =
            viewModelScope.launch {
                _uiState.value =
                    when (val result = repository.getProjects(page = 0, pageSize = PAGE_SIZE)) {
                        is ApiResult.Success -> {
                            nextPage = 1
                            knownTotal = result.data.totalCount
                            pageToCheck = 0
                            lastSyncedAt = clock.millis()
                            ProjectListUiState.Loaded(result.data.projects, canLoadMore = !result.data.isLast)
                        }
                        is ApiResult.Failure -> ProjectListUiState.Error(result.error)
                    }
            }
    }

    /** The server's current version of every page loaded so far (at least the first), one after another. */
    private suspend fun fetchShownPages(): ApiResult<Snapshot> {
        val projects = mutableListOf<Project>()
        val known = HashSet<Long>()
        var page = 0
        while (true) {
            val data =
                when (val result = repository.getProjects(page, PAGE_SIZE)) {
                    is ApiResult.Success -> result.data
                    is ApiResult.Failure -> return result
                }
            page++
            // Same overlap as when loading more: a project can shift onto the next page while we read.
            data.projects.filterTo(projects) { known.add(it.id) }
            if (data.isLast) return ApiResult.Success(Snapshot(projects, isLast = true, pages = page, totalCount = data.totalCount))
            if (page >= nextPage) return ApiResult.Success(Snapshot(projects, isLast = false, pages = page, totalCount = data.totalCount))
        }
    }

    private data class Snapshot(val projects: List<Project>, val isLast: Boolean, val pages: Int, val totalCount: Long?)

    companion object {
        const val PAGE_SIZE = 20

        /** How many pages that bring nothing new are read through before stopping, in case they never end. */
        const val MAX_PAGES_AT_ONCE = 5

        /** A check this soon after the last sync is skipped: nothing is likely to have changed. */
        const val MIN_CHECK_INTERVAL_MS = 10_000L
    }
}

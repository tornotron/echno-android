package org.echno.feature.notification.ui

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
import org.echno.feature.notification.data.NotificationRepository
import org.echno.feature.notification.data.UnreadNotifications
import org.echno.feature.notification.domain.Notification
import org.echno.feature.notification.domain.NotificationPage

/** Which notifications the list shows. */
enum class NotificationFilter { All, Unread }

/** The list under the header. */
sealed interface NotificationFeed {
    data object Loading : NotificationFeed

    /** The first page failed, so there is nothing to show. [AppError.Forbidden] means the user has no inbox here. */
    data class Error(val error: AppError) : NotificationFeed

    /**
     * The notifications loaded so far, newest first. [canLoadMore] while the server has further pages;
     * [loadingMore] while the next one is on its way, and [loadMoreError] when it failed (the list stays,
     * with a way to retry). [refreshing] while the first page is reloaded.
     */
    data class Loaded(
        val notifications: List<Notification>,
        val canLoadMore: Boolean,
        val loadingMore: Boolean = false,
        val loadMoreError: AppError? = null,
        val refreshing: Boolean = false
    ) : NotificationFeed
}

/** Something that failed while the list stayed on screen, shown above it until dismissed or replaced. */
sealed interface NotificationNotice {
    data class RefreshFailed(val error: AppError) : NotificationNotice

    data class MarkReadFailed(val error: AppError) : NotificationNotice

    data class MarkAllReadFailed(val error: AppError) : NotificationNotice
}

/** [unreadCount] is the server's, null until known. */
data class NotificationListUiState(
    val filter: NotificationFilter = NotificationFilter.All,
    val feed: NotificationFeed = NotificationFeed.Loading,
    val unreadCount: Long? = null,
    val markingAllRead: Boolean = false,
    val notice: NotificationNotice? = null
) {
    /** While something is unread, by the server's count or the list's own. */
    val canMarkAllRead: Boolean
        get() {
            val loaded = feed as? NotificationFeed.Loaded ?: return false
            return !markingAllRead && ((unreadCount ?: 0) > 0 || loaded.notifications.any { !it.isRead })
        }
}

/**
 * The signed-in user's inbox, a page at a time, the next page when the list nears its end. Tapping an
 * unread notification marks it read: at once on screen, then on the server, and back to unread if
 * that fails. The unread count is shared through [UnreadNotifications], so the bell on Home follows.
 *
 * The screen is a main section, removed when another is chosen, so each visit starts fresh.
 */
@HiltViewModel
class NotificationListViewModel @Inject constructor(
    private val repository: NotificationRepository,
    private val unreadNotifications: UnreadNotifications
) : ViewModel() {
    private val _uiState = MutableStateFlow(NotificationListUiState())
    val uiState: StateFlow<NotificationListUiState> = _uiState.asStateFlow()

    private var feedJob: Job? = null

    /** Counts first-page loads, so a late answer about an earlier list changes nothing in this one. */
    private var generation = 0

    /**
     * Notifications marked read in this list since its first page loaded. They have left the server's
     * unread list, which moves the ones after them up: with the Unread filter, the next page starts
     * that much earlier.
     */
    private var readHere = 0

    /** A page that brought nothing new although more were said to follow. The next request goes past it. */
    private var stalledPage = -1

    private val pendingReads = mutableSetOf<Long>()

    init {
        viewModelScope.launch {
            unreadNotifications.count.collect { count -> _uiState.update { it.copy(unreadCount = count) } }
        }
        loadFirstPage(refresh = false)
        loadUnreadCount()
    }

    fun selectFilter(filter: NotificationFilter) {
        if (filter == _uiState.value.filter) return
        _uiState.update { it.copy(filter = filter, feed = NotificationFeed.Loading, notice = null) }
        loadFirstPage(refresh = false)
    }

    fun retry() {
        _uiState.update { it.copy(feed = NotificationFeed.Loading, notice = null) }
        loadFirstPage(refresh = false)
        loadUnreadCount()
    }

    /** Reloads the first page, keeping the list on screen until it is in. */
    fun refresh() {
        val feed = _uiState.value.feed as? NotificationFeed.Loaded ?: return
        if (feed.refreshing) return
        _uiState.update {
            it.copy(feed = feed.copy(refreshing = true, loadingMore = false, loadMoreError = null), notice = null)
        }
        loadFirstPage(refresh = true)
        loadUnreadCount()
    }

    /** Loads the next page, unless one is already loading or there is none. Also retries a failed one. */
    fun loadMore() {
        val state = _uiState.value
        val feed = state.feed as? NotificationFeed.Loaded ?: return
        if (!feed.canLoadMore || feed.loadingMore || feed.refreshing) return
        _uiState.update { it.copy(feed = feed.copy(loadingMore = true, loadMoreError = null)) }
        val filter = state.filter
        val offset = (feed.notifications.size - if (filter == NotificationFilter.Unread) readHere else 0).coerceAtLeast(0)
        val shown = feed.notifications.mapTo(HashSet()) { it.id }
        val loadGeneration = generation
        feedJob =
            viewModelScope.launch {
                var page = maxOf(offset / PAGE_SIZE, stalledPage + 1)
                var result = repository.getNotifications(page, PAGE_SIZE, unreadOnly = filter == NotificationFilter.Unread)
                // A page that only repeats what is shown changes nothing on screen, so nothing would ask for the
                // one after it: go on to that here.
                var pagesLeft = MAX_PAGES_AT_ONCE
                while (result.onlyRepeats(shown) && --pagesLeft > 0) {
                    page++
                    result = repository.getNotifications(page, PAGE_SIZE, unreadOnly = filter == NotificationFilter.Unread)
                }
                val answer = result
                val answeredPage = page
                _uiState.update { current ->
                    val currentFeed = current.feed as? NotificationFeed.Loaded
                    if (currentFeed == null || loadGeneration != generation) return@update current
                    when (answer) {
                        is ApiResult.Success -> {
                            // A notification raised since the last page shifts the rest along, so a page can
                            // repeat ones already shown.
                            val known = currentFeed.notifications.mapTo(HashSet()) { it.id }
                            val added = answer.data.notifications.filterNot { it.id in known }.distinctBy { it.id }
                            if (added.isEmpty() && !answer.data.isLast) stalledPage = answeredPage
                            current.copy(
                                feed =
                                currentFeed.copy(
                                    notifications = currentFeed.notifications + added,
                                    canLoadMore = !answer.data.isLast,
                                    loadingMore = false
                                )
                            )
                        }
                        is ApiResult.Failure -> current.copy(feed = currentFeed.copy(loadingMore = false, loadMoreError = answer.error))
                    }
                }
            }
    }

    private fun ApiResult<NotificationPage>.onlyRepeats(shown: Set<Long>): Boolean {
        val page = (this as? ApiResult.Success)?.data ?: return false
        return !page.isLast && page.notifications.isNotEmpty() && page.notifications.all { it.id in shown }
    }

    /** Marks an unread notification read, at once on screen. Does nothing for one already read. */
    fun markAsRead(id: Long) {
        val feed = _uiState.value.feed as? NotificationFeed.Loaded ?: return
        val notification = feed.notifications.firstOrNull { it.id == id } ?: return
        if (notification.isRead || !pendingReads.add(id)) return
        setRead(id, isRead = true)
        val readGeneration = generation
        viewModelScope.launch {
            val result = repository.markAsRead(id)
            pendingReads.remove(id)
            when (result) {
                is ApiResult.Success -> {
                    if (readGeneration == generation) readHere++
                    unreadNotifications.markedRead(1)
                }
                is ApiResult.Failure -> {
                    setRead(id, isRead = false)
                    _uiState.update { it.copy(notice = NotificationNotice.MarkReadFailed(result.error)) }
                }
            }
        }
    }

    fun markAllAsRead() {
        if (!_uiState.value.canMarkAllRead) return
        _uiState.update { it.copy(markingAllRead = true, notice = null) }
        viewModelScope.launch {
            when (val result = repository.markAllAsRead()) {
                is ApiResult.Success -> {
                    unreadNotifications.set(0)
                    _uiState.update { state ->
                        val feed = state.feed as? NotificationFeed.Loaded
                        state.copy(
                            markingAllRead = false,
                            feed =
                            feed?.copy(
                                notifications = feed.notifications.map { it.copy(isRead = true) },
                                // The server's unread list is empty now: nothing further to load.
                                canLoadMore = feed.canLoadMore && state.filter == NotificationFilter.All
                            ) ?: state.feed
                        )
                    }
                }
                is ApiResult.Failure ->
                    _uiState.update { it.copy(markingAllRead = false, notice = NotificationNotice.MarkAllReadFailed(result.error)) }
            }
        }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    private fun loadFirstPage(refresh: Boolean) {
        feedJob?.cancel()
        val loadGeneration = ++generation
        val filter = _uiState.value.filter
        feedJob =
            viewModelScope.launch {
                val result = repository.getNotifications(page = 0, pageSize = PAGE_SIZE, unreadOnly = filter == NotificationFilter.Unread)
                _uiState.update { state ->
                    if (loadGeneration != generation) return@update state
                    when (result) {
                        is ApiResult.Success -> {
                            readHere = 0
                            stalledPage = -1
                            val notifications =
                                result.data.notifications.distinctBy { it.id }.map {
                                    // One being marked read keeps showing as read, whatever the server says yet.
                                    if (it.id in pendingReads) it.copy(isRead = true) else it
                                }
                            state.copy(feed = NotificationFeed.Loaded(notifications, canLoadMore = !result.data.isLast))
                        }
                        is ApiResult.Failure -> {
                            val feed = state.feed as? NotificationFeed.Loaded
                            if (refresh && feed != null) {
                                state.copy(feed = feed.copy(refreshing = false), notice = NotificationNotice.RefreshFailed(result.error))
                            } else {
                                state.copy(feed = NotificationFeed.Error(result.error))
                            }
                        }
                    }
                }
            }
    }

    /** A failed count says nothing: the list says why it failed, if it did. */
    private fun loadUnreadCount() {
        viewModelScope.launch {
            val result = repository.getUnreadCount()
            if (result is ApiResult.Success) unreadNotifications.set(result.data)
        }
    }

    private fun setRead(id: Long, isRead: Boolean) {
        _uiState.update { state ->
            val feed = state.feed as? NotificationFeed.Loaded ?: return@update state
            state.copy(feed = feed.copy(notifications = feed.notifications.map { if (it.id == id) it.copy(isRead = isRead) else it }))
        }
    }

    companion object {
        const val PAGE_SIZE = 20

        /** How many pages that bring nothing new are read through before stopping, in case they never end. */
        const val MAX_PAGES_AT_ONCE = 5
    }
}

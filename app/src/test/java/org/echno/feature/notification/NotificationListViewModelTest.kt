package org.echno.feature.notification

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.session.SelectedOrganization
import org.echno.core.testing.MainDispatcherRule
import org.echno.feature.notification.data.NotificationRepository
import org.echno.feature.notification.data.UnreadNotifications
import org.echno.feature.notification.domain.Notification
import org.echno.feature.notification.domain.NotificationPage
import org.echno.feature.notification.ui.NotificationFeed
import org.echno.feature.notification.ui.NotificationFilter
import org.echno.feature.notification.ui.NotificationListViewModel
import org.echno.feature.notification.ui.NotificationNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NotificationListViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeNotificationRepository()
    private val unreadNotifications = UnreadNotifications(SelectedOrganization().apply { select(5) })

    private fun viewModel() = NotificationListViewModel(repository, unreadNotifications)

    private val NotificationListViewModel.feed get() = uiState.value.feed as NotificationFeed.Loaded

    @Test
    fun `loads the first page and the unread count, and shares the count`() = runTest {
        repository.all = (1L..25).map { notification(it, isRead = it > 3) }
        repository.unreadCount = ApiResult.Success(3)

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals((1L..20).toList(), viewModel.feed.notifications.map { it.id })
        assertTrue(viewModel.feed.canLoadMore)
        assertEquals(3L, viewModel.uiState.value.unreadCount)
        assertEquals(3L, unreadNotifications.count.first())
        assertEquals(listOf(Request(0, unreadOnly = false)), repository.requests)
    }

    @Test
    fun `the next page adds only what isn't shown yet`() = runTest {
        repository.all = (1L..25).map { notification(it) }
        val viewModel = viewModel()
        advanceUntilIdle()
        // A new notification arrives, moving the 20th onto the second page.
        repository.all = listOf(notification(26)) + repository.all

        viewModel.loadMore()
        assertTrue(viewModel.feed.loadingMore)
        advanceUntilIdle()

        assertEquals((1L..25).toList(), viewModel.feed.notifications.map { it.id })
        assertFalse(viewModel.feed.canLoadMore)
    }

    @Test
    fun `tapping one marks it read at once, and the count follows`() = runTest {
        repository.all = listOf(notification(1, isRead = false), notification(2, isRead = false))
        repository.unreadCount = ApiResult.Success(2)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.markAsRead(1)
        assertTrue(viewModel.feed.notifications.first().isRead)
        advanceUntilIdle()

        assertEquals(listOf(1L), repository.markedRead)
        assertEquals(1L, viewModel.uiState.value.unreadCount)

        // Already read: nothing to ask.
        viewModel.markAsRead(1)
        advanceUntilIdle()
        assertEquals(listOf(1L), repository.markedRead)
    }

    @Test
    fun `a read that fails goes back to unread and says so`() = runTest {
        repository.all = listOf(notification(1, isRead = false))
        repository.markReadResult = ApiResult.Failure(AppError.Network)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.markAsRead(1)
        advanceUntilIdle()

        assertFalse(viewModel.feed.notifications.single().isRead)
        assertEquals(NotificationNotice.MarkReadFailed(AppError.Network), viewModel.uiState.value.notice)

        viewModel.dismissNotice()
        assertEquals(null, viewModel.uiState.value.notice)
    }

    @Test
    fun `mark all read clears the list and the count`() = runTest {
        repository.all = listOf(notification(1, isRead = false), notification(2, isRead = true))
        repository.unreadCount = ApiResult.Success(7)
        val viewModel = viewModel()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.canMarkAllRead)

        viewModel.markAllAsRead()
        assertTrue(viewModel.uiState.value.markingAllRead)
        advanceUntilIdle()

        assertTrue(viewModel.feed.notifications.all { it.isRead })
        assertEquals(0L, viewModel.uiState.value.unreadCount)
        assertFalse(viewModel.uiState.value.canMarkAllRead)
        assertEquals(1, repository.markAllRequests)
    }

    @Test
    fun `the unread filter asks for the unread listing`() = runTest {
        repository.all = listOf(notification(1, isRead = false), notification(2, isRead = true))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.selectFilter(NotificationFilter.Unread)
        assertEquals(NotificationFeed.Loading, viewModel.uiState.value.feed)
        advanceUntilIdle()

        assertEquals(listOf(1L), viewModel.feed.notifications.map { it.id })
        assertEquals(Request(0, unreadOnly = true), repository.requests.last())
    }

    @Test
    fun `with the unread filter, reading moves the next page up`() = runTest {
        repository.all = (1L..45).map { notification(it, isRead = false) }
        val viewModel = viewModel()
        viewModel.selectFilter(NotificationFilter.Unread)
        advanceUntilIdle()

        // Reading 20 of the 45 leaves 25 unread on the server: the next unread page is its first again.
        (1L..20).forEach { viewModel.markAsRead(it) }
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(Request(0, unreadOnly = true), repository.requests.last())
        assertEquals((1L..40).toList(), viewModel.feed.notifications.map { it.id })
    }

    @Test
    fun `a page that brings nothing new is followed by the next one`() = runTest {
        repository.all = (1L..60).map { notification(it) }
        val viewModel = viewModel()
        advanceUntilIdle()

        // The server answers with what is already shown, as if its list had moved back.
        repository.pages[1] = ApiResult.Success(NotificationPage(repository.all.take(20), isLast = false, totalCount = 60))
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(0, 1, 2), repository.requests.map { it.page })
        assertEquals((1L..20).toList() + (41L..60).toList(), viewModel.feed.notifications.map { it.id })
    }

    @Test
    fun `a server that repeats itself for ever isn't asked for ever`() = runTest {
        repository.page =
            ApiResult.Success(NotificationPage((1L..20).map { notification(it) }, isLast = false, totalCount = 60))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(1 + NotificationListViewModel.MAX_PAGES_AT_ONCE, repository.requests.size)
        assertFalse(viewModel.feed.loadingMore)
    }

    @Test
    fun `no inbox is an error of its own, and a failed refresh keeps the list`() = runTest {
        repository.page = ApiResult.Failure(AppError.Forbidden(null))
        val viewModel = viewModel()
        advanceUntilIdle()
        assertEquals(NotificationFeed.Error(AppError.Forbidden(null)), viewModel.uiState.value.feed)

        repository.page = null
        repository.all = listOf(notification(1))
        viewModel.retry()
        advanceUntilIdle()

        repository.page = ApiResult.Failure(AppError.Timeout)
        viewModel.refresh()
        assertTrue(viewModel.feed.refreshing)
        advanceUntilIdle()

        assertEquals(listOf(1L), viewModel.feed.notifications.map { it.id })
        assertFalse(viewModel.feed.refreshing)
        assertEquals(NotificationNotice.RefreshFailed(AppError.Timeout), viewModel.uiState.value.notice)
    }
}

data class Request(val page: Int, val unreadOnly: Boolean)

fun notification(id: Long, isRead: Boolean = true) =
    Notification(id, kind = null, title = "Notification $id", message = null, subject = null, isRead = isRead, createdAt = null)

/**
 * Serves [all] (newest first) a page at a time, filtered to the unread ones when asked, the way the
 * server does; or [page] or its entry in [pages] when set. Records what was asked.
 */
class FakeNotificationRepository : NotificationRepository {
    var all: List<Notification> = emptyList()
    var page: ApiResult<NotificationPage>? = null

    /** Answers for single pages, instead of what [all] has there. */
    val pages = mutableMapOf<Int, ApiResult<NotificationPage>>()
    val requests = mutableListOf<Request>()

    var unreadCount: ApiResult<Long> = ApiResult.Success(0)
    var markReadResult: ApiResult<Unit> = ApiResult.Success(Unit)
    val markedRead = mutableListOf<Long>()
    var markAllRequests = 0

    override suspend fun getNotifications(page: Int, pageSize: Int, unreadOnly: Boolean): ApiResult<NotificationPage> {
        requests += Request(page, unreadOnly)
        (pages[page] ?: this.page)?.let { return it }
        val list = if (unreadOnly) all.filterNot { it.isRead } else all
        val content = list.drop(page * pageSize).take(pageSize)
        return ApiResult.Success(NotificationPage(content, isLast = (page + 1) * pageSize >= list.size, totalCount = list.size.toLong()))
    }

    override suspend fun getUnreadCount(): ApiResult<Long> = unreadCount

    override suspend fun markAsRead(id: Long): ApiResult<Unit> {
        markedRead += id
        if (markReadResult is ApiResult.Success) all = all.map { if (it.id == id) it.copy(isRead = true) else it }
        return markReadResult
    }

    override suspend fun markAllAsRead(): ApiResult<Int> {
        markAllRequests++
        val count = all.count { !it.isRead }
        all = all.map { it.copy(isRead = true) }
        return ApiResult.Success(count)
    }
}

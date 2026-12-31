package org.echno.feature.notification

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollToIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.network.ApiResult
import org.echno.core.session.SelectedOrganization
import org.echno.core.ui.AccountActions
import org.echno.core.ui.LayoutWidth
import org.echno.feature.notification.data.NotificationRepository
import org.echno.feature.notification.data.UnreadNotifications
import org.echno.feature.notification.domain.Notification
import org.echno.feature.notification.domain.NotificationPage
import org.echno.feature.notification.ui.NotificationFeed
import org.echno.feature.notification.ui.NotificationListActions
import org.echno.feature.notification.ui.NotificationListContent
import org.echno.feature.notification.ui.NotificationListViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The screen and its ViewModel together: which pages are asked for while the end of the list is in view. */
@RunWith(AndroidJUnit4::class)
class NotificationListPagingTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val repository = PagedNotifications()
    private lateinit var viewModel: NotificationListViewModel

    private fun showScrolledToTheEnd() {
        viewModel = NotificationListViewModel(repository, UnreadNotifications(SelectedOrganization()))
        composeRule.setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            EchnoTheme {
                NotificationListContent(
                    uiState = state,
                    actions = NotificationListActions.None.copy(onLoadMore = viewModel::loadMore, onRefresh = viewModel::refresh),
                    account = AccountActions.None,
                    layoutWidth = LayoutWidth.Compact
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(19)
        composeRule.waitForIdle()
    }

    private fun shownCount() = (viewModel.uiState.value.feed as NotificationFeed.Loaded).notifications.size

    @Test
    fun aPageWithNothingNew_isFollowedByTheNextOne() {
        // Twenty notifications came meanwhile, so page 1 repeats what page 0 had.
        repository.pages += listOf(page(1L..20), page(1L..20), page(21L..40, isLast = true))

        showScrolledToTheEnd()

        composeRule.waitUntil(5_000) { shownCount() == 40 }
        assertEquals(listOf(0, 1, 2), repository.requests)
    }

    @Test
    fun aRefreshDuringTheNextPage_isFollowedByThatPage() {
        repository.pages += listOf(page(1L..20), page(21L..40, isLast = true))
        repository.neverAnsweredOnce = 1
        showScrolledToTheEnd()
        assertEquals(listOf(0, 1), repository.requests)

        composeRule.runOnUiThread { viewModel.refresh() }

        composeRule.waitUntil(5_000) { shownCount() == 40 }
    }

    private fun page(ids: LongRange, isLast: Boolean = false) = NotificationPage(ids.map(::notification), isLast = isLast, totalCount = 40)

    private fun notification(id: Long) =
        Notification(id, kind = null, title = "Notification $id", message = null, subject = null, isRead = true, createdAt = null)
}

private class PagedNotifications : NotificationRepository {
    val pages = mutableListOf<NotificationPage>()
    val requests = mutableListOf<Int>()

    /** The first request for this page hangs until it is cancelled. */
    var neverAnsweredOnce: Int? = null

    override suspend fun getNotifications(page: Int, pageSize: Int, unreadOnly: Boolean): ApiResult<NotificationPage> {
        requests += page
        if (page == neverAnsweredOnce) {
            neverAnsweredOnce = null
            CompletableDeferred<Unit>().await()
        }
        return ApiResult.Success(pages[page])
    }

    override suspend fun getUnreadCount(): ApiResult<Long> = ApiResult.Success(0)

    override suspend fun markAsRead(id: Long): ApiResult<Unit> = error("not used here")

    override suspend fun markAllAsRead(): ApiResult<Int> = error("not used here")
}

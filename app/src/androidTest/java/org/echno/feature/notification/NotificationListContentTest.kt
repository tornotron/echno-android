package org.echno.feature.notification

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDateTime
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.network.AppError
import org.echno.core.ui.AccountActions
import org.echno.core.ui.LayoutWidth
import org.echno.feature.notification.domain.Notification
import org.echno.feature.notification.domain.NotificationKind
import org.echno.feature.notification.ui.NotificationFeed
import org.echno.feature.notification.ui.NotificationFilter
import org.echno.feature.notification.ui.NotificationListActions
import org.echno.feature.notification.ui.NotificationListContent
import org.echno.feature.notification.ui.NotificationListUiState
import org.echno.feature.notification.ui.NotificationNotice
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationListContentTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val now = LocalDateTime.of(2026, 12, 14, 11, 30)
    private val markedRead = mutableListOf<Long>()
    private val filters = mutableListOf<NotificationFilter>()
    private var markAllRequests = 0
    private var retries = 0
    private var dismissals = 0

    private val pending =
        Notification(
            1,
            NotificationKind.LeavePendingApproval,
            "Leave request pending your approval",
            "Ravi Kumar has requested 2.5 days of Casual Leave",
            subject = null,
            isRead = false,
            createdAt = now.minusMinutes(5)
        )
    private val approved =
        Notification(
            2,
            NotificationKind.LeaveApproved,
            title = null,
            message = null,
            subject = null,
            isRead = true,
            createdAt = now.minusDays(1)
        )

    private fun show(state: NotificationListUiState) {
        composeRule.setContent {
            EchnoTheme {
                NotificationListContent(
                    uiState = state,
                    actions =
                    NotificationListActions.None.copy(
                        onSelectFilter = { filters += it },
                        onRetry = { retries++ },
                        onMarkRead = { markedRead += it },
                        onMarkAllRead = { markAllRequests++ },
                        onDismissNotice = { dismissals++ }
                    ),
                    account = AccountActions.None,
                    now = now,
                    layoutWidth = LayoutWidth.Compact
                )
            }
        }
    }

    private fun loaded(vararg notifications: Notification, unreadCount: Long? = 1) =
        NotificationListUiState(feed = NotificationFeed.Loaded(notifications.toList(), canLoadMore = false), unreadCount = unreadCount)

    @Test
    fun showsEachNotificationUnderItsDay() {
        show(loaded(pending, approved))

        composeRule.onNodeWithText("1 unread").assertIsDisplayed()
        composeRule.onNodeWithText("Today").assertIsDisplayed()
        composeRule.onNodeWithText("Leave request pending your approval").assertIsDisplayed()
        composeRule.onNodeWithText("Leave · 5 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("Yesterday").assertIsDisplayed()
        // Untitled: named by its kind.
        composeRule.onNodeWithText("Leave approved").assertIsDisplayed()
    }

    @Test
    fun tappingAnUnreadOneMarksItRead() {
        show(loaded(pending, approved))

        composeRule.onNode(hasText("Ravi Kumar", substring = true) and hasClickAction()).performClick()
        // A read one does nothing.
        composeRule.onNodeWithText("Leave approved").performClick()

        assertEquals(listOf(1L), markedRead)
    }

    @Test
    fun theFiltersAndMarkAllRead() {
        show(loaded(pending))

        composeRule.onNode(hasText("Unread") and isSelectable()).performClick()
        composeRule.onNodeWithText("Mark all read").performClick()

        assertEquals(listOf(NotificationFilter.Unread), filters)
        assertEquals(1, markAllRequests)
    }

    @Test
    fun nothingUnreadIsAllCaughtUp() {
        show(loaded(approved, unreadCount = 0))

        composeRule.onNodeWithText("You're all caught up").assertIsDisplayed()
        composeRule.onNodeWithText("Mark all read").assertIsNotEnabled()
    }

    @Test
    fun aFailedReadSaysSoUntilDismissed() {
        show(loaded(pending).copy(notice = NotificationNotice.MarkReadFailed(AppError.Network)))

        composeRule.onNodeWithText("Couldn't mark it as read", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()

        assertEquals(1, dismissals)
    }

    @Test
    fun noInboxIsExplainedNotRetried() {
        show(NotificationListUiState(feed = NotificationFeed.Error(AppError.Forbidden(null))))

        composeRule.onNodeWithText("No inbox for this account").assertIsDisplayed()
    }

    @Test
    fun aFailureOffersToTryAgain() {
        show(NotificationListUiState(feed = NotificationFeed.Error(AppError.Network)))

        composeRule.onNodeWithText("Try Again").performClick()

        assertEquals(1, retries)
    }
}

package org.echno.feature.notification.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDateTime
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import org.echno.R
import org.echno.core.designsystem.component.ChoiceTrack
import org.echno.core.designsystem.component.EmptyState
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.LoadingState
import org.echno.core.designsystem.component.OutlineButton
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.component.StatusDot
import org.echno.core.designsystem.component.TagTone
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.network.AppError
import org.echno.core.ui.AccountActions
import org.echno.core.ui.AccountMenu
import org.echno.core.ui.LayoutWidth
import org.echno.core.ui.TabletPreviews
import org.echno.core.ui.currentLayoutWidth
import org.echno.core.ui.messageRes
import org.echno.feature.notification.domain.Notification
import org.echno.feature.notification.domain.NotificationKind
import org.echno.feature.notification.domain.NotificationSubject

@Composable
fun NotificationListScreen(account: AccountActions, modifier: Modifier = Modifier, viewModel: NotificationListViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    NotificationListContent(
        uiState = uiState,
        actions =
        NotificationListActions(
            onSelectFilter = viewModel::selectFilter,
            onRetry = viewModel::retry,
            onRefresh = viewModel::refresh,
            onLoadMore = viewModel::loadMore,
            onMarkRead = viewModel::markAsRead,
            onMarkAllRead = viewModel::markAllAsRead,
            onDismissNotice = viewModel::dismissNotice
        ),
        account = account,
        modifier = modifier
    )
}

/** What the user can do on the screen, one callback each. */
data class NotificationListActions(
    val onSelectFilter: (NotificationFilter) -> Unit,
    val onRetry: () -> Unit,
    val onRefresh: () -> Unit,
    val onLoadMore: () -> Unit,
    val onMarkRead: (Long) -> Unit,
    val onMarkAllRead: () -> Unit,
    val onDismissNotice: () -> Unit
) {
    companion object {
        val None = NotificationListActions({}, {}, {}, {}, {}, {}, {})
    }
}

/**
 * The inbox: how many are unread, All or only Unread, and Mark all read in the header; below, the
 * notifications as cards under Today, Yesterday and Earlier, newest first. An unread card is tinted,
 * with a dot, and tapping it marks it read. Pulling down reloads; the next page loads near the end.
 * [now] places each notification in time; it is fixed in previews and tests.
 */
@Composable
fun NotificationListContent(
    uiState: NotificationListUiState,
    actions: NotificationListActions,
    account: AccountActions,
    modifier: Modifier = Modifier,
    now: LocalDateTime = remember(uiState) { LocalDateTime.now() },
    layoutWidth: LayoutWidth = currentLayoutWidth()
) {
    val maxWidth = if (layoutWidth == LayoutWidth.Compact) 640.dp else 720.dp
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenHeader(
                stringResource(R.string.nav_notifications),
                modifier = Modifier.widthIn(max = maxWidth),
                subtitle = uiState.unreadCount?.let { unreadSummary(it) },
                actions = { AccountMenu(account) }
            ) {
                FilterRow(uiState, actions)
            }
            Box(Modifier.weight(1f)) {
                when (val feed = uiState.feed) {
                    NotificationFeed.Loading -> LoadingState()
                    is NotificationFeed.Error ->
                        if (feed.error is AppError.Forbidden) {
                            // Not a failure to retry: the user has no employee record here, so no inbox.
                            EmptyState(
                                title = stringResource(R.string.notifications_no_inbox_title),
                                message = stringResource(R.string.notifications_no_inbox_message),
                                modifier = Modifier.navigationBarsPadding()
                            )
                        } else {
                            ErrorState(
                                title = stringResource(R.string.notifications_error_title),
                                message = stringResource(feed.error.messageRes()),
                                onRetry = actions.onRetry
                            )
                        }
                    is NotificationFeed.Loaded -> LoadedFeed(uiState, feed, actions, now, maxWidth)
                }
            }
        }
    }
}

@Composable
private fun unreadSummary(count: Long): String = if (count > 0) {
    pluralStringResource(R.plurals.notifications_unread_count, count.toPluralQuantity(), count)
} else {
    stringResource(R.string.notifications_all_caught_up)
}

/** All or Unread, and Mark all read beside them while anything is unread. */
@Composable
private fun FilterRow(uiState: NotificationListUiState, actions: NotificationListActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        ChoiceTrack(
            options = NotificationFilter.entries,
            selected = uiState.filter,
            onSelect = actions.onSelectFilter,
            label = { stringResource(it.labelRes()) },
            modifier = Modifier.weight(1f)
        )
        OutlineButton(
            stringResource(R.string.notifications_mark_all_read),
            onClick = actions.onMarkAllRead,
            enabled = uiState.canMarkAllRead,
            height = 52.dp
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LoadedFeed(
    uiState: NotificationListUiState,
    feed: NotificationFeed.Loaded,
    actions: NotificationListActions,
    now: LocalDateTime,
    maxWidth: Dp
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        NoticeBanner(uiState.notice, actions, Modifier.widthIn(max = maxWidth).padding(horizontal = 20.dp))
        PullToRefreshBox(isRefreshing = feed.refreshing, onRefresh = actions.onRefresh, modifier = Modifier.weight(1f)) {
            if (feed.notifications.isEmpty()) {
                // Scrolls, so pulling it down refreshes too.
                val unreadOnly = uiState.filter == NotificationFilter.Unread
                EmptyState(
                    title =
                    stringResource(if (unreadOnly) R.string.notifications_all_caught_up else R.string.notifications_empty_title),
                    message =
                    stringResource(if (unreadOnly) R.string.notifications_unread_empty_message else R.string.notifications_empty_message),
                    modifier = Modifier.navigationBarsPadding()
                )
            } else {
                NotificationList(feed, actions, now, maxWidth)
            }
        }
    }
}

@Composable
private fun NotificationList(feed: NotificationFeed.Loaded, actions: NotificationListActions, now: LocalDateTime, maxWidth: Dp) {
    val listState = rememberLazyListState()
    // Asks for the next page once the last few cards come into view. Restarts after each page, so a page
    // too short to fill the screen still leads to the next one. A failed page waits for its Retry button.
    val autoLoad = feed.canLoadMore && feed.loadMoreError == null
    LaunchedEffect(listState, autoLoad, feed.notifications.size) {
        if (!autoLoad) return@LaunchedEffect
        snapshotFlow {
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: return@snapshotFlow false
            lastVisible >= layout.totalItemsCount - LOAD_AHEAD
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { actions.onLoadMore() }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier.widthIn(max = maxWidth).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            groupedNotifications(feed.notifications, now, actions.onMarkRead)
            if (feed.loadingMore || feed.loadMoreError != null) {
                item(contentType = "footer") { LoadMoreFooter(feed.loadMoreError, onRetry = actions.onLoadMore) }
            }
        }
    }
}

/** The cards, with a heading wherever the day group changes. */
private fun LazyListScope.groupedNotifications(notifications: List<Notification>, now: LocalDateTime, onMarkRead: (Long) -> Unit) {
    var previous: DayGroup? = null
    notifications.forEach { notification ->
        val group = dayGroup(notification.createdAt, now)
        if (group != previous) {
            val first = previous == null
            // Keyed by the card it heads: a list with an undated notification can repeat a group.
            item(key = "group-${notification.id}", contentType = "group") { GroupHeading(group, first) }
            previous = group
        }
        item(key = notification.id, contentType = "notification") {
            NotificationCard(notification, now, onMarkRead = { onMarkRead(notification.id) })
        }
    }
}

@Composable
private fun GroupHeading(group: DayGroup, first: Boolean) {
    Text(
        stringResource(group.labelRes()),
        modifier = Modifier.padding(top = if (first) 4.dp else 12.dp, bottom = 2.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * The kind's icon, then the title, the message, and what part of the app it is from and when. An unread
 * one is tinted, with a bold title and a dot; TalkBack says "Unread", reads it as one item, and offers
 * "double-tap to Mark as read". A read one does nothing when tapped.
 */
@Composable
private fun NotificationCard(notification: Notification, now: LocalDateTime, onMarkRead: () -> Unit) {
    val unread = !notification.isRead
    val unreadLabel = stringResource(R.string.notifications_unread)
    val markReadLabel = stringResource(R.string.notifications_mark_read)
    val interaction =
        if (unread) {
            Modifier.clickable(onClickLabel = markReadLabel, role = Role.Button, onClick = onMarkRead)
        } else {
            Modifier
        }
    Surface(
        modifier =
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .then(interaction)
            .semantics(mergeDescendants = true) { if (unread) stateDescription = unreadLabel },
        shape = MaterialTheme.shapes.large,
        color = if (unread) EchnoTheme.colors.infoContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            KindIcon(notification.kind)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    Text(
                        notification.title ?: stringResource(notification.kind.titleRes()),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium
                    )
                    if (unread) StatusDot(EchnoTheme.colors.info, Modifier.padding(top = 9.dp))
                }
                notification.message?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                metaLine(notification, now)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** "Leave · 5 min ago": the part of the app and the time, whichever are known. */
@Composable
private fun metaLine(notification: Notification, now: LocalDateTime): String? {
    val category = notification.kind?.category?.let { stringResource(it.labelRes()) }
    val time = timeAgo(notification.createdAt, now)?.label(now)
    return listOfNotNull(category, time).takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

@Composable
private fun KindIcon(kind: NotificationKind?) {
    val colors = EchnoTheme.colors
    val (container, content) =
        when (kind.tone()) {
            TagTone.Neutral -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
            TagTone.Info -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
            // The amber itself is too light for an icon on its tint.
            TagTone.Warning -> colors.warningContainer to colors.amberText
            TagTone.Success -> colors.successContainer to colors.success
            TagTone.Danger -> colors.dangerContainer to colors.danger
        }
    Surface(modifier = Modifier.size(40.dp), shape = MaterialTheme.shapes.small, color = container, contentColor = content) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(kind.iconRes()), contentDescription = null, modifier = Modifier.size(22.dp))
        }
    }
}

/**
 * Says what failed while the list stayed on screen (a refresh, marking read), with a way to try the
 * refresh again or to dismiss it. TalkBack announces it when it appears.
 */
@Composable
private fun NoticeBanner(notice: NotificationNotice?, actions: NotificationListActions, modifier: Modifier = Modifier) {
    // Keeps showing the last notice while it animates out.
    var shown by remember { mutableStateOf(notice) }
    if (notice != null) shown = notice
    AnimatedVisibility(visible = notice != null, modifier = modifier) {
        val current = shown ?: return@AnimatedVisibility
        val (messageRes, error) =
            when (current) {
                is NotificationNotice.RefreshFailed -> R.string.notifications_refresh_error to current.error
                is NotificationNotice.MarkReadFailed -> R.string.notifications_mark_read_error to current.error
                is NotificationNotice.MarkAllReadFailed -> R.string.notifications_mark_all_error to current.error
            }
        val (action, onAction) =
            if (current is NotificationNotice.RefreshFailed) {
                stringResource(R.string.action_retry) to actions.onRefresh
            } else {
                stringResource(R.string.action_ok) to actions.onDismissNotice
            }
        Surface(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Row(
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(messageRes, stringResource(error.messageRes())),
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlineButton(action, onClick = onAction, height = 48.dp, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}

/** Under the last card: a spinner while the next page loads, or why it didn't and a way to try again. */
@Composable
private fun LoadMoreFooter(error: AppError?, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 72.dp).navigationBarsPadding(), contentAlignment = Alignment.Center) {
        if (error == null) {
            CircularProgressIndicator(Modifier.size(32.dp), color = MaterialTheme.colorScheme.primary)
        } else {
            Column(
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    stringResource(R.string.notifications_load_more_error, stringResource(error.messageRes())),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlineButton(stringResource(R.string.action_retry), onClick = onRetry, height = 48.dp)
            }
        }
    }
}

private fun NotificationFilter.labelRes(): Int = when (this) {
    NotificationFilter.All -> R.string.notifications_filter_all
    NotificationFilter.Unread -> R.string.notifications_filter_unread
}

/** Plural rules only need the quantity's category; a count past Int's range reads as "other". */
private fun Long.toPluralQuantity(): Int = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

/** How many cards before the end the next page is asked for. */
private const val LOAD_AHEAD = 5

private val previewNow = LocalDateTime.of(2026, 12, 14, 11, 30)

private val previewNotifications =
    listOf(
        Notification(
            1,
            NotificationKind.LeavePendingApproval,
            "Leave request pending your approval",
            "Ravi Kumar has requested 2.5 days of Casual Leave from 2026-12-16 to 2026-12-18",
            NotificationSubject("LEAVE_REQUEST", 241),
            isRead = false,
            createdAt = previewNow.minusMinutes(5)
        ),
        Notification(
            2,
            NotificationKind.MaterialLowStock,
            "Cement running low",
            "OPC 53 at Riverside Residences is below its reorder level: 40 bags left.",
            NotificationSubject("MATERIAL", 18),
            isRead = false,
            createdAt = previewNow.minusHours(3)
        ),
        Notification(
            3,
            NotificationKind.LeaveApproved,
            "Leave approved",
            "Your Sick Leave on 2026-12-12 was approved.",
            NotificationSubject("LEAVE_REQUEST", 230),
            isRead = true,
            createdAt = previewNow.minusDays(1).withHour(9).withMinute(16)
        ),
        Notification(
            4,
            NotificationKind.DocumentReversalRejected,
            null,
            "The reversal of GRN-2026-0042 was rejected.",
            null,
            isRead = true,
            createdAt = previewNow.minusDays(6)
        ),
        Notification(5, null, "Welcome to Echno", null, null, isRead = true, createdAt = null)
    )

private val previewState =
    NotificationListUiState(
        feed = NotificationFeed.Loaded(previewNotifications, canLoadMore = true, loadingMore = true),
        unreadCount = 2
    )

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NotificationListPreview() {
    EchnoTheme {
        NotificationListContent(previewState, NotificationListActions.None, AccountActions.None, now = previewNow)
    }
}

@Preview(showSystemUi = true)
@Composable
private fun NotificationListNoticePreview() {
    EchnoTheme {
        NotificationListContent(
            previewState.copy(
                feed = NotificationFeed.Loaded(previewNotifications.take(2), canLoadMore = false),
                filter = NotificationFilter.Unread,
                notice = NotificationNotice.MarkReadFailed(AppError.Network)
            ),
            NotificationListActions.None,
            AccountActions.None,
            now = previewNow
        )
    }
}

@Preview(showSystemUi = true)
@Composable
private fun NotificationListEmptyPreview() {
    EchnoTheme {
        NotificationListContent(
            NotificationListUiState(feed = NotificationFeed.Loaded(emptyList(), canLoadMore = false), unreadCount = 0),
            NotificationListActions.None,
            AccountActions.None,
            now = previewNow
        )
    }
}

@Preview(showSystemUi = true)
@Composable
private fun NotificationListNoInboxPreview() {
    EchnoTheme {
        NotificationListContent(
            NotificationListUiState(feed = NotificationFeed.Error(AppError.Forbidden(null))),
            NotificationListActions.None,
            AccountActions.None,
            now = previewNow
        )
    }
}

@TabletPreviews
@Composable
private fun NotificationListTabletPreview() {
    EchnoTheme {
        NotificationListContent(
            previewState,
            NotificationListActions.None,
            AccountActions.None,
            now = previewNow,
            layoutWidth = LayoutWidth.Expanded
        )
    }
}

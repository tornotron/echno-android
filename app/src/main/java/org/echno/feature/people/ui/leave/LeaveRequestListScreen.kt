package org.echno.feature.people.ui.leave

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import org.echno.R
import org.echno.core.designsystem.component.ChoiceTrack
import org.echno.core.designsystem.component.EmptyState
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.IconTile
import org.echno.core.designsystem.component.LoadingState
import org.echno.core.designsystem.component.OutlineButton
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.component.Tag
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.network.AppError
import org.echno.core.ui.messageRes
import org.echno.feature.people.domain.LeaveRequest
import org.echno.feature.people.domain.LeaveSource
import org.echno.feature.people.domain.LeaveStatus
import org.echno.feature.people.ui.InitialsAvatar
import org.echno.feature.people.ui.dateRange
import org.echno.feature.people.ui.daysText
import org.echno.feature.people.ui.labelRes
import org.echno.feature.people.ui.leaveEmpty
import org.echno.feature.people.ui.leaveTypeIcon
import org.echno.feature.people.ui.tone

@Composable
fun LeaveRequestListScreen(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: LeaveRequestListViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LeaveRequestListContent(
        uiState = uiState,
        onBack = onBack,
        onSelectTab = viewModel::selectTab,
        onRetry = viewModel::retry,
        onRefresh = viewModel::refresh,
        onLoadMore = viewModel::loadMore,
        modifier = modifier
    )
}

/**
 * Leave requests, newest first: everyone's, those waiting for the user, or their own, switched in a track
 * under the title when the user has more than one. Each shows who, the type, the dates and days, and its
 * status. The next page loads as the list nears its end; pulling down refreshes.
 */
@Composable
fun LeaveRequestListContent(
    uiState: LeaveListUiState,
    onBack: () -> Unit,
    onSelectTab: (LeaveTab) -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenHeader(
                stringResource(R.string.people_section_leaves),
                modifier = Modifier.widthIn(max = MaxWidth),
                subtitle = stringResource(R.string.people_leave_list_subtitle),
                onBack = onBack
            ) {
                if (uiState.tabs.size > 1) {
                    ChoiceTrack(
                        options = uiState.tabs,
                        selected = uiState.tab,
                        onSelect = onSelectTab,
                        label = { stringResource(it.titleRes()) }
                    )
                }
            }
            Box(Modifier.weight(1f).widthIn(max = MaxWidth)) {
                when (val results = uiState.results) {
                    LeaveListResults.Loading -> LoadingState()
                    LeaveListResults.NoAccess ->
                        EmptyState(
                            title = stringResource(R.string.people_leave_no_access),
                            modifier = Modifier.navigationBarsPadding()
                        )
                    is LeaveListResults.Error ->
                        ErrorState(
                            title = stringResource(R.string.people_leave_error_title),
                            message = stringResource(results.error.messageRes()),
                            onRetry = onRetry
                        )
                    is LeaveListResults.Loaded -> LoadedRequests(results, uiState.tab, onRefresh, onLoadMore)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LoadedRequests(results: LeaveListResults.Loaded, tab: LeaveTab?, onRefresh: () -> Unit, onLoadMore: () -> Unit) {
    PullToRefreshBox(isRefreshing = results.refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        if (results.requests.isEmpty()) {
            // Scrolls, so pulling it down refreshes too.
            EmptyState(title = stringResource(leaveEmpty(tab.asSource())), modifier = Modifier.navigationBarsPadding())
        } else {
            RequestColumn(results, mine = tab == LeaveTab.Mine, awaitingMe = tab == LeaveTab.AwaitingMe, onLoadMore = onLoadMore)
        }
    }
}

@Composable
private fun RequestColumn(results: LeaveListResults.Loaded, mine: Boolean, awaitingMe: Boolean, onLoadMore: () -> Unit) {
    val listState = rememberLazyListState()
    // Asks for the next page once the last few rows come into view. A failed page waits for its Retry button.
    val autoLoad = results.canLoadMore && results.loadMoreError == null
    LaunchedEffect(listState, autoLoad, results.requests.size) {
        if (!autoLoad) return@LaunchedEffect
        snapshotFlow {
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: return@snapshotFlow false
            lastVisible >= layout.totalItemsCount - LOAD_AHEAD
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { onLoadMore() }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(results.requests, key = { it.id }) { request -> RequestCard(request, mine, showApprover = !awaitingMe) }
        if (results.loadingMore || results.loadMoreError != null) {
            item(contentType = "footer") { LoadMoreFooter(results.loadMoreError, onRetry = onLoadMore) }
        }
    }
}

/**
 * Who asked (or, for one's own, the type beside its icon), the type, dates and days, and the status. A
 * request still waiting says whose decision it waits for, except in the user's own queue.
 */
@Composable
private fun RequestCard(request: LeaveRequest, mine: Boolean, showApprover: Boolean) {
    val type = request.leaveType ?: stringResource(R.string.people_leave_type_unknown)
    Surface(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Row(
            Modifier.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (mine) {
                IconTile(
                    leaveTypeIcon(type, null),
                    EchnoTheme.colors.infoContainer,
                    EchnoTheme.colors.info,
                    size = 44.dp,
                    iconSize = 24.dp
                )
            } else {
                InitialsAvatar(request.employeeName, size = 44.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (mine) type else request.employeeName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val days = request.totalDays?.let { daysText(it) }
                val dates = dateRange(request.startDate, request.endDate)
                val detail = listOfNotNull(type.takeUnless { mine }, dates, days).joinToString(" · ")
                if (detail.isNotEmpty()) {
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val approver = request.approverName
                if (showApprover && request.status == LeaveStatus.Pending && approver != null) {
                    Text(
                        stringResource(R.string.people_leave_waiting_for, approver),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            request.status?.let { Tag(stringResource(it.labelRes()), tone = it.tone()) }
        }
    }
}

/** Under the last row: a spinner while the next page loads, or why it didn't and a way to try again. */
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
                    stringResource(R.string.people_leave_list_load_more_error, stringResource(error.messageRes())),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlineButton(stringResource(R.string.action_retry), onClick = onRetry, height = 48.dp)
            }
        }
    }
}

private fun LeaveTab.titleRes(): Int = when (this) {
    LeaveTab.Everyone -> R.string.people_leave_tab_all
    LeaveTab.AwaitingMe -> R.string.people_leave_tab_awaiting
    LeaveTab.Mine -> R.string.people_leave_tab_mine
}

/** Which empty message a tab's list has; the ids in the source don't matter for it. */
private fun LeaveTab?.asSource(): LeaveSource = when (this) {
    LeaveTab.Everyone, null -> LeaveSource.Organization(0)
    LeaveTab.AwaitingMe -> LeaveSource.AwaitingMe
    LeaveTab.Mine -> LeaveSource.Mine(0)
}

private val MaxWidth = 640.dp

/** How many rows before the end the next page is asked for. */
private const val LOAD_AHEAD = 5

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LeaveRequestListPreview() {
    val day = LocalDate.of(2026, 12, 23)
    EchnoTheme {
        LeaveRequestListContent(
            LeaveListUiState(
                tabs = LeaveTab.entries,
                tab = LeaveTab.Everyone,
                results =
                LeaveListResults.Loaded(
                    listOf(
                        LeaveRequest(
                            1,
                            "Rakesh Kumar",
                            "Annual Leave",
                            day,
                            day.plusDays(2),
                            startHalf = false,
                            endHalf = false,
                            totalDays = 3.0,
                            status = LeaveStatus.Pending,
                            approverName = "Asha Menon"
                        ),
                        LeaveRequest(
                            2,
                            "Sneha Menon",
                            "Sick Leave",
                            day.minusDays(3),
                            day.minusDays(3),
                            startHalf = false,
                            endHalf = true,
                            totalDays = 0.5,
                            status = LeaveStatus.Approved,
                            approverName = null
                        ),
                        LeaveRequest(3, "Arjun Joseph", null, null, null, false, false, null, LeaveStatus.Rejected, null)
                    ),
                    canLoadMore = false
                )
            ),
            onBack = {},
            onSelectTab = {},
            onRetry = {},
            onRefresh = {},
            onLoadMore = {}
        )
    }
}

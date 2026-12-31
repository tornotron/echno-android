package org.echno.feature.project.ui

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import org.echno.R
import org.echno.core.designsystem.component.EmptyState
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.LoadingState
import org.echno.core.designsystem.component.OutlineButton
import org.echno.core.designsystem.component.ProgressBar
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.component.Tag
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.network.AppError
import org.echno.core.ui.AccountActions
import org.echno.core.ui.AccountMenu
import org.echno.core.ui.LayoutWidth
import org.echno.core.ui.TabletPreviews
import org.echno.core.ui.currentLayoutWidth
import org.echno.core.ui.messageRes
import org.echno.feature.project.domain.Project
import org.echno.feature.project.domain.ProjectStatus
import org.echno.feature.project.domain.ProjectType

@Composable
fun ProjectListScreen(
    account: AccountActions,
    onOpenProject: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProjectListViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // While the list is in view: checks once when it appears (back from another screen, or the app back from
    // the background), then every UPDATE_CHECK_PERIOD. Stops while another screen is on top or the app is in
    // the background, so nothing is fetched that no one would see.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                viewModel.checkForUpdates()
                delay(UPDATE_CHECK_PERIOD)
            }
        }
    }
    ProjectListContent(
        uiState = uiState,
        onRetry = viewModel::retry,
        onLoadMore = viewModel::loadMore,
        onRefresh = viewModel::refresh,
        onOpenProject = onOpenProject,
        account = account,
        modifier = modifier
    )
}

/**
 * Projects are cards in a grid: one column on phones and tablets held upright (the phone layout,
 * capped in width), two on a tablet on its side. The next page loads as the list nears its end.
 * A banner above the list asks the user to refresh when the projects changed; pulling down refreshes too.
 */
@Composable
fun ProjectListContent(
    uiState: ProjectListUiState,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onOpenProject: (Long) -> Unit,
    account: AccountActions,
    modifier: Modifier = Modifier,
    layoutWidth: LayoutWidth = currentLayoutWidth()
) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            ScreenHeader(stringResource(R.string.projects_title), actions = { AccountMenu(account) })
            Box(Modifier.weight(1f)) {
                when (uiState) {
                    ProjectListUiState.Loading -> LoadingState()
                    is ProjectListUiState.Error ->
                        ErrorState(
                            title = stringResource(R.string.projects_error_title),
                            message = stringResource(uiState.error.messageRes()),
                            onRetry = onRetry
                        )
                    is ProjectListUiState.Loaded ->
                        LoadedProjects(uiState, onLoadMore, onRefresh, onOpenProject, wide = layoutWidth == LayoutWidth.Expanded)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LoadedProjects(
    state: ProjectListUiState.Loaded,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onOpenProject: (Long) -> Unit,
    wide: Boolean
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RefreshNotice(
            state,
            onRefresh,
            Modifier.widthIn(max = if (wide) 1040.dp else 640.dp).padding(horizontal = 20.dp)
        )
        PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = onRefresh, modifier = Modifier.weight(1f)) {
            if (state.projects.isEmpty()) {
                // Scrolls, so pulling it down refreshes too.
                EmptyState(
                    title = stringResource(R.string.projects_empty_title),
                    message = stringResource(R.string.projects_empty_message),
                    modifier = Modifier.navigationBarsPadding()
                )
            } else {
                ProjectGrid(state, onLoadMore, onOpenProject, wide)
            }
        }
    }
}

/**
 * Asks for a refresh when a check found the projects changed, or says the last refresh failed. The list
 * underneath stays usable. TalkBack announces it when it appears.
 */
@Composable
private fun RefreshNotice(state: ProjectListUiState.Loaded, onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    val notice =
        when {
            state.refreshing -> null
            state.refreshError != null ->
                Notice(
                    stringResource(R.string.projects_refresh_error, stringResource(state.refreshError.messageRes())),
                    stringResource(R.string.action_retry)
                )
            state.updatesAvailable -> Notice(stringResource(R.string.projects_updates_available), stringResource(R.string.action_refresh))
            else -> null
        }
    // Keeps showing the last notice while it animates out.
    var shown by remember { mutableStateOf(notice) }
    if (notice != null) shown = notice
    AnimatedVisibility(visible = notice != null, modifier = modifier) {
        val (message, action) = shown ?: return@AnimatedVisibility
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
                    message,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlineButton(action, onClick = onRefresh, height = 48.dp, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}

private data class Notice(val message: String, val action: String)

@Composable
private fun ProjectGrid(state: ProjectListUiState.Loaded, onLoadMore: () -> Unit, onOpenProject: (Long) -> Unit, wide: Boolean) {
    val gridState = rememberLazyGridState()
    // Asks for the next page once the last few cards come into view. Restarts after each page, so a page
    // too short to fill the screen still leads to the next one, and after a refresh, which may have replaced
    // a page still on its way. A failed page waits for its Retry button.
    val autoLoad = state.canLoadMore && state.loadMoreError == null && !state.loadingMore && !state.refreshing
    LaunchedEffect(gridState, autoLoad, state.projects.size) {
        if (!autoLoad) return@LaunchedEffect
        snapshotFlow {
            val layout = gridState.layoutInfo
            // Nothing is visible before the first layout; that isn't the end of the list.
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: return@snapshotFlow false
            lastVisible >= layout.totalItemsCount - LOAD_AHEAD
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { onLoadMore() }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (wide) 2 else 1),
            state = gridState,
            modifier = Modifier.widthIn(max = if (wide) 1040.dp else 640.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(state.projects, key = { it.id }) { project -> ProjectCard(project, onOpen = { onOpenProject(project.id) }) }
            if (state.loadingMore || state.loadMoreError != null) {
                item(span = { GridItemSpan(maxLineSpan) }, contentType = "footer") {
                    LoadMoreFooter(state.loadMoreError, onRetry = onLoadMore)
                }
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
                // Announced when it replaces the spinner, like the full-screen error.
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    stringResource(R.string.projects_load_more_error, stringResource(error.messageRes())),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlineButton(stringResource(R.string.action_retry), onClick = onRetry, height = 48.dp)
            }
        }
    }
}

/**
 * The status, name, what and where it is, how far along (a large figure and a bar), and when it runs.
 * Tapping it opens the project's page. TalkBack reads it as one item and says "double-tap to View Details".
 */
@Composable
private fun ProjectCard(project: Project, onOpen: () -> Unit) {
    val openLabel = stringResource(R.string.projects_action_view)
    Surface(
        modifier =
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpen),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    project.status?.let { Tag(stringResource(it.labelRes()), Modifier.padding(bottom = 4.dp), tone = it.tone()) }
                    Text(project.name, style = MaterialTheme.typography.titleMedium)
                    projectSubtitle(project)?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                project.progress?.let { ProgressFigure(it) }
            }
            project.progress?.let { ProgressBar(it) }
            dateRange(project.startDate, project.endDate)?.let {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painterResource(R.drawable.ic_calendar),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** "68%" over "Complete", at the top right of a card. */
@Composable
private fun ProgressFigure(progress: Int) {
    Column(horizontalAlignment = Alignment.End) {
        Text(stringResource(R.string.projects_progress_value, progress), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.projects_progress_label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** How often the list checks for changes while it stays in view. Not live: a change shows within this long. */
private val UPDATE_CHECK_PERIOD = 30.seconds

/** How many cards before the end the next page is asked for. */
private const val LOAD_AHEAD = 5

private val previewProjects =
    listOf(
        Project(
            42,
            "Tower B, Riverside Residences",
            ProjectStatus.Open,
            ProjectType.Residential,
            city = "Kochi",
            state = "Kerala",
            progress = 35,
            startDate = LocalDate.of(2026, 9, 1),
            endDate = LocalDate.of(2027, 6, 30)
        ),
        Project(
            43,
            "NH 66 Flyover, Edappally",
            ProjectStatus.OnHold,
            ProjectType.Infrastructure,
            city = "Kochi",
            state = null,
            progress = 62,
            startDate = LocalDate.of(2025, 4, 1),
            endDate = null
        ),
        Project(
            44,
            "Malabar Mall",
            ProjectStatus.Completed,
            ProjectType.Commercial,
            city = "Kozhikode",
            state = "Kerala",
            progress = 100,
            startDate = null,
            endDate = LocalDate.of(2026, 3, 31)
        ),
        Project(45, "#45", status = null, type = null, city = null, state = null, progress = null, startDate = null, endDate = null)
    )

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ProjectListPreview() {
    EchnoTheme {
        ProjectListContent(
            ProjectListUiState.Loaded(previewProjects, canLoadMore = true, loadMoreError = AppError.Network, updatesAvailable = true),
            onRetry = {},
            onLoadMore = {},
            onRefresh = {},
            onOpenProject = {},
            account = AccountActions.None
        )
    }
}

@Preview(showSystemUi = true)
@Composable
private fun ProjectListEmptyPreview() {
    EchnoTheme {
        ProjectListContent(
            ProjectListUiState.Loaded(emptyList(), canLoadMore = false),
            onRetry = {},
            onLoadMore = {},
            onRefresh = {},
            onOpenProject = {},
            account = AccountActions.None
        )
    }
}

@TabletPreviews
@Composable
private fun ProjectListTabletPreview() {
    EchnoTheme {
        ProjectListContent(
            ProjectListUiState.Loaded(previewProjects, canLoadMore = true, loadingMore = true),
            onRetry = {},
            onLoadMore = {},
            onRefresh = {},
            onOpenProject = {},
            account = AccountActions.None,
            layoutWidth = LayoutWidth.Expanded
        )
    }
}

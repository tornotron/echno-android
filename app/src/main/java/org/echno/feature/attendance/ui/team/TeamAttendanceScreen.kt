package org.echno.feature.attendance.ui.team

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.echno.R
import org.echno.core.designsystem.component.EmptyState
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.LoadingState
import org.echno.core.designsystem.component.OptionSheet
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.component.SheetOption
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.ui.Stat
import org.echno.core.ui.messageRes
import org.echno.feature.attendance.ui.mark.PickerField
import org.echno.feature.attendance.ui.mark.longDate
import org.echno.feature.attendance.ui.overview.DaySummary

@Composable
fun TeamAttendanceScreen(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: TeamAttendanceViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    TeamAttendanceContent(
        uiState = uiState,
        onBack = onBack,
        onRetry = viewModel::retry,
        onSelectProject = viewModel::selectProject,
        onPreviousDay = viewModel::previousDay,
        onNextDay = viewModel::nextDay,
        onLoadMore = viewModel::loadMore,
        modifier = modifier
    )
}

/** A project's day: the project and the date to look at, then each person's punches, hours and status. */
@Composable
fun TeamAttendanceContent(
    uiState: TeamAttendanceUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectProject: (Long) -> Unit,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val projects = (uiState.projects as? Stat.Ready)?.value.orEmpty()
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenHeader(
                stringResource(R.string.attendance_team_title),
                modifier = Modifier.widthIn(max = MaxWidth),
                subtitle = stringResource(R.string.attendance_team_subtitle),
                onBack = onBack
            ) {
                if (projects.isNotEmpty()) {
                    PickerField(
                        projects.firstOrNull { it.id == uiState.projectId }?.name ?: stringResource(R.string.attendance_project_choose),
                        R.drawable.ic_projects,
                        onClick = { picking = true }
                    )
                    DaySwitcher(uiState, onPreviousDay, onNextDay)
                }
            }
            Box(Modifier.weight(1f).widthIn(max = MaxWidth)) {
                when (val loaded = uiState.projects) {
                    Stat.Loading -> LoadingState()
                    Stat.NoAccess ->
                        EmptyState(title = stringResource(R.string.attendance_team_no_access), modifier = Modifier.navigationBarsPadding())
                    is Stat.Failed ->
                        ErrorState(
                            title = stringResource(R.string.attendance_error_title),
                            message = stringResource(loaded.error.messageRes()),
                            onRetry = onRetry
                        )
                    is Stat.Ready ->
                        if (loaded.value.isEmpty()) {
                            EmptyState(
                                title = stringResource(R.string.attendance_project_none),
                                modifier = Modifier.navigationBarsPadding()
                            )
                        } else {
                            DayList(uiState, onRetry, onLoadMore)
                        }
                }
            }
        }
    }
    if (picking) {
        OptionSheet(
            title = stringResource(R.string.attendance_project_choose),
            options = projects.map { SheetOption(it.id, it.name) },
            selected = uiState.projectId,
            onSelect = {
                onSelectProject(it)
                picking = false
            },
            onDismiss = { picking = false }
        )
    }
}

/** "‹ 23 Dec 2026 ›"; no further forward than today. */
@Composable
private fun DaySwitcher(uiState: TeamAttendanceUiState, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious) {
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = stringResource(R.string.attendance_day_previous),
                modifier = Modifier.rotate(180f)
            )
        }
        Text(
            uiState.date.format(longDate()),
            modifier = Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        IconButton(onClick = onNext, enabled = uiState.canGoForward) {
            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = stringResource(R.string.attendance_day_next))
        }
    }
}

@Composable
private fun DayList(uiState: TeamAttendanceUiState, onRetry: () -> Unit, onLoadMore: () -> Unit) {
    when (val days = uiState.days) {
        Stat.Loading -> LoadingState()
        Stat.NoAccess ->
            EmptyState(title = stringResource(R.string.attendance_team_no_access), modifier = Modifier.navigationBarsPadding())
        is Stat.Failed -> ErrorState(message = stringResource(days.error.messageRes()), onRetry = onRetry)
        is Stat.Ready ->
            if (days.value.isEmpty()) {
                EmptyState(title = stringResource(R.string.attendance_team_empty), modifier = Modifier.navigationBarsPadding())
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(days.value, key = { it.id }) { day ->
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = cardBorder()
                        ) {
                            Box(Modifier.fillMaxWidth().padding(16.dp)) { DaySummary(day, showName = true) }
                        }
                    }
                    if (uiState.canLoadMore) {
                        item(contentType = "more") {
                            Box(Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = Alignment.Center) {
                                TextButton(onClick = onLoadMore, enabled = !uiState.loadingMore) {
                                    Text(stringResource(R.string.attendance_show_more))
                                }
                            }
                        }
                    }
                }
            }
    }
}

private val MaxWidth = 640.dp

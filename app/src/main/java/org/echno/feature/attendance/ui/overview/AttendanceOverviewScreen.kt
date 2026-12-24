package org.echno.feature.attendance.ui.overview

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.echno.R
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.LoadingState
import org.echno.core.designsystem.component.OutlineButton
import org.echno.core.designsystem.component.PrimaryButton
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.component.SectionHeader
import org.echno.core.designsystem.component.Tag
import org.echno.core.designsystem.component.TagTone
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.Stat
import org.echno.core.ui.messageRes
import org.echno.feature.attendance.domain.AttendanceDay
import org.echno.feature.attendance.domain.AttendanceStatus
import org.echno.feature.attendance.domain.ClockEvent
import org.echno.feature.attendance.domain.ClockEventType
import org.echno.feature.attendance.domain.Decision
import org.echno.feature.attendance.ui.doneRes
import org.echno.feature.attendance.ui.durationText
import org.echno.feature.attendance.ui.formatTime
import org.echno.feature.attendance.ui.labelRes
import org.echno.feature.attendance.ui.mark.RetryNote
import org.echno.feature.attendance.ui.mark.SmallSpinner
import org.echno.feature.attendance.ui.mark.longDate
import org.echno.feature.attendance.ui.tone
import org.echno.feature.people.domain.PeopleAccess

/** Where the Attendance section leads. Navigation hands these in. */
data class AttendanceNavigation(
    val onBack: () -> Unit,
    val onMark: () -> Unit,
    val onRequest: () -> Unit,
    val onOpenHistory: () -> Unit,
    val onOpenApprovals: () -> Unit,
    val onOpenTeam: () -> Unit
) {
    companion object {
        val None = AttendanceNavigation({}, {}, {}, {}, {}, {})
    }
}

@Composable
fun AttendanceOverviewScreen(
    navigation: AttendanceNavigation,
    modifier: Modifier = Modifier,
    viewModel: AttendanceOverviewViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back from marking or a request, today's punches and the queue are read again.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.reload() }
    }
    AttendanceOverviewContent(uiState, navigation, onRetry = viewModel::retry, modifier = modifier)
}

/**
 * The Attendance section: today at each project with its punches, Mark Attendance and Request Attendance,
 * then the month, the approvals waiting on the user, and, for a role that reads it, a project's day.
 */
@Composable
fun AttendanceOverviewContent(
    uiState: AttendanceOverviewUiState,
    navigation: AttendanceNavigation,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenHeader(
                stringResource(R.string.attendance_title),
                modifier = Modifier.widthIn(max = MaxWidth),
                subtitle = stringResource(R.string.attendance_subtitle),
                onBack = navigation.onBack
            )
            when (val access = uiState.access) {
                Stat.Loading -> LoadingState()
                is Stat.Failed ->
                    ErrorState(
                        title = stringResource(R.string.attendance_error_title),
                        message = stringResource(access.error.messageRes()),
                        onRetry = onRetry
                    )
                Stat.NoAccess ->
                    ErrorState(
                        title = stringResource(R.string.attendance_error_title),
                        message = stringResource(R.string.attendance_no_employee),
                        onRetry = onRetry
                    )
                is Stat.Ready -> Loaded(uiState, access.value, navigation, onRetry)
            }
        }
    }
}

@Composable
private fun Loaded(uiState: AttendanceOverviewUiState, access: PeopleAccess, navigation: AttendanceNavigation, onRetry: () -> Unit) {
    Column(
        Modifier
            .widthIn(max = MaxWidth)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader(stringResource(R.string.attendance_today_title) + " · " + uiState.date.format(longDate()))
        TodayCard(uiState.today, onRetry)
        if (access.employeeId != null) {
            PrimaryButton(stringResource(R.string.attendance_mark), onClick = navigation.onMark, modifier = Modifier.fillMaxWidth())
            OutlineButton(stringResource(R.string.attendance_request), onClick = navigation.onRequest, modifier = Modifier.fillMaxWidth())
        }
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest, border = cardBorder()) {
            Column {
                val rows =
                    buildList {
                        if (access.employeeId != null) {
                            add(
                                PlaceRow(
                                    R.drawable.ic_calendar,
                                    R.string.attendance_my_title,
                                    R.string.attendance_my_description,
                                    waiting = null,
                                    onOpen = navigation.onOpenHistory
                                )
                            )
                        }
                        add(
                            PlaceRow(
                                R.drawable.ic_approvals,
                                R.string.attendance_approvals_title,
                                R.string.attendance_approvals_description,
                                (uiState.offSiteWaiting as? Stat.Ready)?.value?.takeIf { it > 0 },
                                navigation.onOpenApprovals
                            )
                        )
                        if (access.canSeeProjectDay) {
                            add(
                                PlaceRow(
                                    R.drawable.ic_people,
                                    R.string.attendance_team_title,
                                    R.string.attendance_team_description,
                                    waiting = null,
                                    onOpen = navigation.onOpenTeam
                                )
                            )
                        }
                    }
                rows.forEachIndexed { index, row ->
                    if (index > 0) HorizontalDivider(Modifier.padding(start = 56.dp), color = EchnoTheme.colors.cardRule)
                    Place(row)
                }
            }
        }
    }
}

private data class PlaceRow(
    @param:DrawableRes val icon: Int,
    val title: Int,
    val description: Int,
    val waiting: Long?,
    val onOpen: () -> Unit
)

@Composable
private fun Place(row: PlaceRow) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = row.onOpen)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painterResource(row.icon),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(row.title), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(row.description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        row.waiting?.let {
            val count = it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            Tag(pluralStringResource(R.plurals.attendance_approvals_count, count, count), tone = TagTone.Warning)
        }
        Icon(
            painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurface
        )
    }
}

/** Today at each project: its punches with their times, the hours so far and the day's status. */
@Composable
private fun TodayCard(today: Stat<List<AttendanceDay>>, onRetry: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest, border = cardBorder()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (today) {
                Stat.Loading -> SmallSpinner()
                Stat.NoAccess -> Muted(stringResource(R.string.attendance_no_employee))
                is Stat.Failed -> RetryNote(stringResource(today.error.messageRes()), onRetry)
                is Stat.Ready ->
                    if (today.value.isEmpty()) {
                        Muted(stringResource(R.string.attendance_today_none))
                    } else {
                        today.value.forEachIndexed { index, day ->
                            if (index > 0) HorizontalDivider(color = EchnoTheme.colors.cardRule)
                            DaySummary(day)
                        }
                    }
            }
        }
    }
}

/** A project's day: its name and status, then each punch, then the hours worked. */
@Composable
internal fun DaySummary(day: AttendanceDay, showName: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                (if (showName) day.employeeName else day.projectName) ?: "",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall
            )
            day.status?.let { Tag(stringResource(it.labelRes()), tone = it.tone()) }
        }
        day.events.forEach { PunchLine(it) }
        day.workMinutes?.takeIf { it > 0 }?.let {
            Muted(stringResource(R.string.attendance_worked, durationText(it)))
        }
        day.offSiteDecision?.let { OffSiteDecisionNote(it) }
    }
}

/** Where the decision on an off-site day stands: waiting, approved or rejected. */
@Composable
internal fun OffSiteDecisionNote(decision: Decision) {
    val colors = EchnoTheme.colors
    val (text, color) =
        when (decision) {
            Decision.Pending -> R.string.attendance_awaiting_decision to colors.amberText
            Decision.Approved -> R.string.attendance_off_site_approved to colors.success
            Decision.Rejected -> R.string.attendance_off_site_rejected to colors.danger
        }
    Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = color)
}

/** "Checked in 09:02 · Off site", with who marked it when someone else did. */
@Composable
private fun PunchLine(event: ClockEvent) {
    val parts =
        listOfNotNull(
            event.time?.let { stringResource(R.string.attendance_event_at, stringResource(event.type.doneRes()), formatTime(it)) }
                ?: stringResource(event.type.doneRes()),
            stringResource(R.string.attendance_off_site).takeIf { event.withinSite == false },
            event.recordedBy?.let { stringResource(R.string.attendance_marked_by, it) }
        )
    Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private val MaxWidth = 640.dp

@Preview(showSystemUi = true)
@Composable
private fun AttendanceOverviewPreview() {
    val day = LocalDate.of(2026, 12, 23)
    EchnoTheme {
        AttendanceOverviewContent(
            AttendanceOverviewUiState(
                date = day,
                access = Stat.Ready(PeopleAccess(5, 42, emptyMap())),
                today =
                Stat.Ready(
                    listOf(
                        AttendanceDay(
                            id = 1,
                            employeeId = 42,
                            employeeName = "Asha Menon",
                            date = day,
                            projectId = 7,
                            projectName = "Riverside Housing Project",
                            status = AttendanceStatus.PendingRegularization,
                            events =
                            listOf(
                                ClockEvent(ClockEventType.CheckIn, LocalDateTime.of(day, LocalTime.of(9, 2)), true, 12.0, null, null, false)
                            ),
                            workMinutes = 185,
                            breakMinutes = null,
                            late = false,
                            leftEarly = false,
                            offSiteDecision = null
                        )
                    )
                ),
                offSiteWaiting = Stat.Ready(3)
            ),
            AttendanceNavigation.None,
            onRetry = {}
        )
    }
}

package org.echno.feature.people.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDate
import org.echno.R
import org.echno.core.designsystem.component.BrandBar
import org.echno.core.designsystem.component.DashboardText
import org.echno.core.designsystem.component.PagePadding
import org.echno.core.designsystem.component.TileShape
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.network.AppError
import org.echno.core.ui.AccountActions
import org.echno.core.ui.AccountMenu
import org.echno.core.ui.LayoutWidth
import org.echno.core.ui.Stat
import org.echno.core.ui.TabletPreviews
import org.echno.core.ui.currentLayoutWidth
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.Attendance
import org.echno.feature.people.domain.AttendanceDay
import org.echno.feature.people.domain.DashboardScope
import org.echno.feature.people.domain.Headcount
import org.echno.feature.people.domain.LeaveBalance
import org.echno.feature.people.domain.LeaveRequest
import org.echno.feature.people.domain.LeaveSource
import org.echno.feature.people.domain.LeaveStatus
import org.echno.feature.people.domain.OnSite
import org.echno.feature.people.domain.PeopleAccess
import org.echno.feature.people.domain.PeopleDashboard

@Composable
fun PeopleScreen(
    account: AccountActions,
    navigation: PeopleNavigation,
    modifier: Modifier = Modifier,
    viewModel: PeopleViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Each time the dashboard comes back into view (from the employee list, or the app from the background),
    // figures older than a minute are reloaded quietly. Nothing is fetched while it is covered.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.refreshIfStale() }
    }
    PeopleContent(
        uiState = uiState,
        account = account,
        navigation = navigation,
        onRetry = viewModel::retry,
        onRefresh = viewModel::refresh,
        modifier = modifier
    )
}

/**
 * The People dashboard, drawn to its reference design: the title with the section menu and Add Employee
 * (for those who can invite), today's figures, shortcuts to the sections, the workforce and today's
 * attendance, and leave requests and the user's leave balance. What the backend can't give yet (the
 * split by workforce) shows "Coming soon". One column on phones; on wider windows
 * the cards go in pairs. Pulling down refreshes everything.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleContent(
    uiState: PeopleUiState,
    account: AccountActions,
    navigation: PeopleNavigation,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    layoutWidth: LayoutWidth = currentLayoutWidth()
) {
    val inPairs = layoutWidth != LayoutWidth.Compact
    val access = (uiState.access as? Stat.Ready)?.value
    val canInvite = access?.canInvite == true
    val sections = PeopleSection.entries.filter { it != PeopleSection.RolesPermissions || access?.canSeeRoles == true }

    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val refreshState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = uiState.refreshing,
            onRefresh = onRefresh,
            state = refreshState,
            // The page runs under the status bar, so the spinner is moved below it.
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = refreshState,
                    isRefreshing = uiState.refreshing,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding()
                )
            }
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    Modifier
                        .widthIn(max = if (layoutWidth == LayoutWidth.Expanded) 1120.dp else 680.dp)
                        .fillMaxWidth()
                        .padding(horizontal = PagePadding),
                    verticalArrangement = Arrangement.spacedBy(SectionGap)
                ) {
                    Header(account, navigation, sections, canInvite)
                    if (uiState.refreshFailed) RefreshFailedNotice()
                    DashboardFigures(uiState.dashboard, navigation, onRetry)
                    ShortcutsSection(navigation.onOpenSection)
                    val dashboard = (uiState.dashboard as? Stat.Ready)?.value
                    if (dashboard != null) {
                        CardPair(
                            inPairs,
                            first = { WorkforceOverviewCard(dashboard.headcount, it) },
                            second = { TodaysAttendanceCard(dashboard, it) }
                        )
                    }
                    CardPair(
                        inPairs,
                        first = {
                            LeaveRequestsCard(
                                feed = uiState.leaveRequests,
                                onViewAll = { navigation.onOpenSection(PeopleSection.Leaves) },
                                onRetry = onRetry,
                                modifier = it
                            )
                        },
                        second = { LeaveBalanceCard(uiState.leaveBalances, it) }
                    )
                }
            }
        }
    }
}

/** The space between one section and the next. */
private val SectionGap = 14.dp

/**
 * The brand bar with the account, then the serif "People" and Add Employee on one line, and what the
 * module is for under them. Add Employee shows only to those whose role can invite. People is a main
 * section, so there is no back arrow: the navigation bar leads elsewhere.
 */
@Composable
private fun Header(account: AccountActions, navigation: PeopleNavigation, sections: List<PeopleSection>, canInvite: Boolean) {
    Column {
        BrandBar { AccountMenu(account) }
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.people_title),
                modifier = Modifier.weight(1f).semantics { heading() },
                style = DashboardText.greeting,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (canInvite) AddEmployeeButton(navigation.onAddEmployee)
        }
        Text(
            stringResource(R.string.people_subtitle),
            style = DashboardText.subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        SectionPicker(sections, navigation.onOpenSection)
    }
}

/** "+ Add Employee": a navy pill. */
@Composable
private fun AddEmployeeButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 44.dp),
        shape = CircleShape,
        colors =
        ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ),
        contentPadding = PaddingValues(start = 12.dp, end = 16.dp)
    ) {
        Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.people_add_employee), style = DashboardText.segment, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/**
 * "Employees ▾" in a white pill, opening the menu of the parts of People the user can open, each with its icon. Employees is
 * ticked: this dashboard is its overview. Choosing a part opens it.
 */
@Composable
private fun SectionPicker(sections: List<PeopleSection>, onOpenSection: (PeopleSection) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val current = PeopleSection.Employees
    val currentTitle = stringResource(current.titleRes)
    val description = stringResource(R.string.people_section_picker, currentTitle)
    Box {
        Surface(
            onClick = { expanded = true },
            modifier =
            Modifier
                .widthIn(min = 200.dp)
                .heightIn(min = 44.dp)
                .semantics {
                    contentDescription = description
                    role = Role.DropdownList
                },
            shape = TileShape,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = cardBorder()
        ) {
            // At least as wide as the design's pill, the chevron at its end.
            Row(
                Modifier.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(currentTitle, style = DashboardText.bodyStrong, maxLines = 1)
                Spacer(Modifier.width(24.dp))
                Icon(
                    painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp).rotate(90f),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ) {
            sections.forEach { section ->
                DropdownMenuItem(
                    text = { Text(stringResource(section.titleRes), style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Icon(painterResource(section.iconRes), contentDescription = null, modifier = Modifier.size(22.dp)) },
                    trailingIcon = { if (section == current) CurrentTick() },
                    onClick = {
                        expanded = false
                        onOpenSection(section)
                    }
                )
            }
        }
    }
}

/** The tick beside the part of People in view. */
@Composable
private fun CurrentTick() {
    Icon(painterResource(R.drawable.ic_approvals), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
}

/** Shown above the page when a refresh couldn't reach everything; what did load is still shown. */
@Composable
private fun RefreshFailedNotice() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Text(
            stringResource(R.string.people_refresh_failed),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

/**
 * Two cards side by side, of equal height, on wider windows; one above the other on phones. Each card gets
 * the modifier that sizes it. Cards in a pair must not measure themselves lazily or by constraints.
 */
@Composable
private fun CardPair(inPairs: Boolean, first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    if (inPairs) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            first(Modifier.weight(1f).fillMaxHeight())
            second(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(SectionGap)) {
            first(Modifier.fillMaxWidth())
            second(Modifier.fillMaxWidth())
        }
    }
}

// Previews: made-up figures for the designer's eye only; the app shows nothing it didn't load.

private val previewDay = LocalDate.of(2026, 12, 23)

internal val previewDashboard =
    PeopleDashboard(
        date = previewDay,
        workingDay = true,
        scope = DashboardScope.Organization,
        headcount = Headcount(total = 214, active = 196, probation = 14, onLeaveStatus = 4, onLeave = 12, onHalfDayLeave = 2),
        onSite = OnSite(onSite = 181, present = 187, outsideGeofence = 3),
        attendance =
        Attendance(
            today = AttendanceDay(previewDay, 92.6, present = 187, expected = 202),
            lastWeek = AttendanceDay(previewDay.minusDays(7), 89.6, present = 181, expected = 202),
            changeVsLastWeek = 3.0,
            trend =
            listOf(82.1, 85.0, 86.2, 84.9, 92.6).mapIndexed { index, percent ->
                AttendanceDay(previewDay.minusDays((4 - index).toLong()), percent, present = 0, expected = 0)
            }
        ),
        pendingLeaveApprovals = 2
    )

internal val previewAccess =
    PeopleAccess(organizationId = 5, employeeId = 42, grants = mapOf(PeopleAccess.TEAM_INVITE to setOf(AccessScope.All)))

private fun previewRequest(id: Long, name: String, type: String, from: Long, to: Long, status: LeaveStatus) = LeaveRequest(
    id = id,
    employeeName = name,
    leaveType = type,
    startDate = previewDay.plusDays(from),
    endDate = previewDay.plusDays(to),
    startHalf = false,
    endHalf = false,
    totalDays = (to - from + 1).toDouble(),
    status = status,
    approverName = null
)

internal val previewState =
    PeopleUiState(
        dashboard = Stat.Ready(previewDashboard),
        access = Stat.Ready(previewAccess),
        leaveRequests =
        Stat.Ready(
            LeaveFeed(
                LeaveSource.Organization(5),
                listOf(
                    previewRequest(1, "Rakesh Kumar", "Annual Leave", 0, 2, LeaveStatus.Pending),
                    previewRequest(2, "Sneha Menon", "Maternity Leave", 4, 101, LeaveStatus.Pending),
                    previewRequest(3, "Arjun Joseph", "Paternity Leave", 6, 12, LeaveStatus.Approved)
                )
            )
        ),
        leaveBalances =
        Stat.Ready(
            listOf(
                LeaveBalance("Annual Leave", "AL", used = 18.0, pending = 0.0, entitled = 24.0),
                LeaveBalance("Sick Leave", "SL", used = 6.0, pending = 0.0, entitled = 12.0),
                LeaveBalance("Casual Leave", "CL", used = 1.5, pending = 1.0, entitled = 8.0)
            )
        )
    )

@Preview(name = "Light", showSystemUi = true, heightDp = 2000)
@Preview(name = "Dark", showSystemUi = true, heightDp = 2000, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PeoplePreview() {
    EchnoTheme {
        PeopleContent(previewState, AccountActions.None, PeopleNavigation.None, {}, {}, layoutWidth = LayoutWidth.Compact)
    }
}

@Preview(name = "Project manager", showSystemUi = true, heightDp = 1600)
@Composable
private fun PeopleProjectManagerPreview() {
    EchnoTheme {
        PeopleContent(
            previewState.copy(
                dashboard = Stat.Ready(previewDashboard.copy(scope = DashboardScope.AssignedProjects, headcount = null)),
                access = Stat.Ready(previewAccess.copy(grants = emptyMap())),
                leaveBalances = Stat.NoAccess
            ),
            AccountActions.None,
            PeopleNavigation.None,
            {},
            {},
            layoutWidth = LayoutWidth.Compact
        )
    }
}

@Preview(name = "Failed", showSystemUi = true)
@Composable
private fun PeopleErrorPreview() {
    EchnoTheme {
        PeopleContent(
            PeopleUiState(
                dashboard = Stat.Failed(AppError.Network),
                leaveRequests = Stat.Failed(AppError.Network),
                leaveBalances = Stat.Loading
            ),
            AccountActions.None,
            PeopleNavigation.None,
            {},
            {},
            layoutWidth = LayoutWidth.Compact
        )
    }
}

@TabletPreviews
@Composable
private fun PeopleTabletPreview() {
    EchnoTheme {
        PeopleContent(previewState, AccountActions.None, PeopleNavigation.None, {}, {}, layoutWidth = LayoutWidth.Expanded)
    }
}

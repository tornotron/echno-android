package org.echno.feature.people.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.format.DateTimeFormatter
import org.echno.R
import org.echno.core.designsystem.component.AdaptiveGrid
import org.echno.core.designsystem.component.CardNote
import org.echno.core.designsystem.component.DashboardText
import org.echno.core.designsystem.component.ErrorCard
import org.echno.core.designsystem.component.FigureChip
import org.echno.core.designsystem.component.FillBar
import org.echno.core.designsystem.component.IconTile
import org.echno.core.designsystem.component.NoteCard
import org.echno.core.designsystem.component.SectionLoading
import org.echno.core.designsystem.component.SectionTitle
import org.echno.core.designsystem.component.SmallComingSoonTag
import org.echno.core.designsystem.component.TileShape
import org.echno.core.designsystem.component.WhiteCard
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.component.fourOrTwo
import org.echno.core.designsystem.component.rememberNumberFormat
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.Stat
import org.echno.core.ui.messageRes
import org.echno.feature.people.domain.AttendanceDay
import org.echno.feature.people.domain.DashboardScope
import org.echno.feature.people.domain.Headcount
import org.echno.feature.people.domain.LeaveBalance
import org.echno.feature.people.domain.LeaveRequest
import org.echno.feature.people.domain.LeaveSource
import org.echno.feature.people.domain.PeopleDashboard

// The sections of the People dashboard, top to bottom, drawn to the reference design in the dashboards'
// small type (DashboardText). Where a phone is too narrow or the text too large, the grids show fewer across.

// Today's figures

/**
 * Total employees, on site, not checked in and on leave, four across (two by two on small phones or with
 * large text), each with a fact that goes with it. A figure the user's role doesn't cover shows a dash
 * and "No access". Total opens the employee list, On Leave the leave requests.
 */
@Composable
internal fun DashboardFigures(dashboard: Stat<PeopleDashboard>, navigation: PeopleNavigation, onRetry: () -> Unit) {
    when (dashboard) {
        Stat.Loading -> SectionLoading(height = 120.dp)
        Stat.NoAccess -> NoteCard(stringResource(R.string.people_dashboard_no_access))
        is Stat.Failed ->
            ErrorCard(stringResource(R.string.people_dashboard_error_title), stringResource(dashboard.error.messageRes()), onRetry)
        is Stat.Ready -> {
            FigureGrid(dashboard.value, navigation)
            if (dashboard.value.scope == DashboardScope.AssignedProjects) {
                Text(
                    stringResource(R.string.people_scope_projects),
                    style = DashboardText.small,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FigureGrid(dashboard: PeopleDashboard, navigation: PeopleNavigation) {
    val colors = EchnoTheme.colors
    val number = rememberNumberFormat()
    val headcount = dashboard.headcount
    val onSite = dashboard.onSite
    val today = dashboard.attendance?.today
    AdaptiveGrid(columns = fourOrTwo(), count = 4, gap = 8.dp) { index, modifier ->
        when (index) {
            0 ->
                FigureCard(
                    R.drawable.ic_people,
                    colors.info,
                    headcount?.total?.let { number.format(it) },
                    stringResource(R.string.people_stat_total),
                    modifier,
                    onClick = { navigation.onOpenSection(PeopleSection.Employees) }
                ) {
                    if (headcount == null) {
                        NoAccessChip()
                    } else {
                        GoodChip(pluralStringResource(R.plurals.people_stat_active, headcount.active, headcount.active))
                    }
                }
            1 ->
                FigureCard(
                    R.drawable.ic_people,
                    colors.success,
                    onSite?.onSite?.let { number.format(it) },
                    stringResource(R.string.people_stat_on_site),
                    modifier
                ) {
                    when {
                        onSite == null -> NoAccessChip()
                        onSite.outsideGeofence > 0 ->
                            FigureChip(
                                pluralStringResource(R.plurals.people_stat_off_site, onSite.outsideGeofence, onSite.outsideGeofence),
                                colors.amberText,
                                colors.warningContainer
                            )
                    }
                }
            2 ->
                FigureCard(
                    R.drawable.ic_attendance,
                    colors.amberText,
                    // On a weekly off or a holiday nobody is missing.
                    today?.takeIf { dashboard.workingDay }?.notCheckedIn?.let { number.format(it) },
                    stringResource(R.string.people_stat_not_checked_in),
                    modifier
                ) {
                    when {
                        today == null -> NoAccessChip()
                        !dashboard.workingDay -> PlainChip(stringResource(R.string.people_chip_day_off))
                    }
                }
            else ->
                FigureCard(
                    R.drawable.ic_account,
                    colors.danger,
                    headcount?.onLeave?.let { number.format(it) },
                    stringResource(R.string.people_stat_on_leave),
                    modifier,
                    onClick = { navigation.onOpenSection(PeopleSection.Leaves) }
                ) {
                    when {
                        headcount == null -> NoAccessChip()
                        headcount.onHalfDayLeave > 0 -> {
                            val halfDay = headcount.onHalfDayLeave
                            PlainChip(pluralStringResource(R.plurals.people_stat_half_day, halfDay, halfDay))
                        }
                    }
                }
        }
    }
}

/**
 * A white card: a coloured icon, the figure (a dash when there is none), what it counts, and a pill at the
 * bottom, level across the row. With [onClick] the whole card opens what the figure counts.
 */
@Composable
private fun FigureCard(
    @DrawableRes icon: Int,
    tint: Color,
    value: String?,
    label: String,
    modifier: Modifier,
    onClick: (() -> Unit)? = null,
    chip: @Composable () -> Unit
) {
    val clickable = onClick?.let { Modifier.clip(TileShape).clickable(role = Role.Button, onClick = it) } ?: Modifier
    Surface(
        modifier.then(clickable).semantics(mergeDescendants = true) {},
        shape = TileShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Column(Modifier.fillMaxHeight().padding(start = 10.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp), tint = tint)
            Spacer(Modifier.height(6.dp))
            Text(
                value ?: stringResource(R.string.people_value_missing),
                style = DashboardText.figure,
                color = if (value != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(label, style = DashboardText.label, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            Spacer(Modifier.weight(1f).heightIn(min = 6.dp))
            chip()
        }
    }
}

@Composable
private fun GoodChip(text: String) {
    FigureChip(text, EchnoTheme.colors.success, EchnoTheme.colors.successContainer)
}

@Composable
private fun PlainChip(text: String) {
    FigureChip(text, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant)
}

@Composable
private fun NoAccessChip() {
    PlainChip(stringResource(R.string.people_chip_no_access))
}

// Shortcuts

/**
 * The main parts of People as white tiles, all across in one row (fewer across on small phones or
 * with large text). Employees is tinted: the dashboard is its overview. Each opens its part.
 */
@Composable
internal fun ShortcutsSection(onOpenSection: (PeopleSection) -> Unit) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val shortcuts = PeopleSection.shortcuts
    AdaptiveGrid(
        columns = { width ->
            (shortcuts.size downTo 2).firstOrNull { columns -> (width - TileGap * (columns - 1)) / columns >= 62.dp * fontScale } ?: 2
        },
        count = shortcuts.size,
        gap = TileGap
    ) { index, modifier ->
        val section = shortcuts[index]
        val title = stringResource(section.titleRes)
        val current = section == PeopleSection.Employees
        val colors = EchnoTheme.colors
        Surface(
            onClick = { onOpenSection(section) },
            modifier = modifier.heightIn(min = 72.dp).semantics { contentDescription = title },
            shape = TileShape,
            color = if (current) colors.infoContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
            border = if (current) BorderStroke(1.dp, colors.info.copy(alpha = 0.24f)) else cardBorder()
        ) {
            Column(
                Modifier.padding(horizontal = 3.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
            ) {
                Icon(
                    painterResource(section.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = if (current) colors.info else MaterialTheme.colorScheme.primary
                )
                Text(
                    title,
                    modifier = Modifier.clearAndSetSemantics {},
                    style = DashboardText.tile.copy(hyphens = Hyphens.Auto),
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2
                )
            }
        }
    }
}

private val TileGap = 6.dp

// Workforce overview

/**
 * The headcount in the middle of a ring, and the workforce it splits into. The backend doesn't classify
 * employees as site, office, contractors and others yet, so the ring is plain and each category says
 * "Coming soon" where its count would be.
 */
@Composable
internal fun WorkforceOverviewCard(headcount: Headcount?, modifier: Modifier) {
    val colors = EchnoTheme.colors
    val total = headcount?.total?.let { rememberNumberFormat().format(it) }
    val categories =
        listOf(
            colors.success to R.string.people_overview_site,
            colors.info to R.string.people_overview_office,
            MaterialTheme.colorScheme.secondary to R.string.people_overview_contractors,
            colors.violet to R.string.people_overview_others
        )
    WhiteCard(modifier) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CardHeading(stringResource(R.string.people_overview_title))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                HeadcountRing(total)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    categories.forEach { (color, label) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).background(color, CircleShape))
                            Text(
                                stringResource(label),
                                modifier = Modifier.weight(1f),
                                style = DashboardText.body,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            SmallComingSoonTag()
                        }
                    }
                }
            }
        }
    }
}

/** The headcount inside a grey ring, where the split by workforce will be drawn. TalkBack reads it as one sentence. */
@Composable
private fun HeadcountRing(total: String?) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val shown = total ?: stringResource(R.string.people_value_missing)
    val description = stringResource(R.string.people_overview_description, shown)
    Box(Modifier.size(104.dp).clearAndSetSemantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 12.dp.toPx()
            drawCircle(track, radius = size.minDimension / 2 - stroke / 2, style = Stroke(width = stroke))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(shown, style = DashboardText.bigFigure, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            Text(
                stringResource(R.string.people_overview_employees),
                style = DashboardText.small,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// Today's attendance

/**
 * Present as a share of those expected, how many of how many, the change from the same day last week, and
 * the last five working days as green bars, today's the strongest. A project manager's figures cover their
 * projects, and say so.
 */
@Composable
internal fun TodaysAttendanceCard(dashboard: PeopleDashboard, modifier: Modifier) {
    val attendance = dashboard.attendance
    val number = rememberNumberFormat()
    WhiteCard(modifier) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CardHeading(stringResource(R.string.people_attendance_title), Modifier.weight(1f))
                if (dashboard.scope == DashboardScope.AssignedProjects && attendance != null) {
                    FigureChip(
                        stringResource(R.string.people_attendance_your_projects),
                        EchnoTheme.colors.info,
                        EchnoTheme.colors.infoContainer
                    )
                }
            }
            if (attendance == null) {
                Text(
                    stringResource(R.string.people_attendance_no_access),
                    style = DashboardText.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val today = attendance.today
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            today.percent?.let { stringResource(R.string.people_attendance_percent, formatPercent(it)) }
                                ?: stringResource(R.string.people_value_missing),
                            style = AttendanceFigure,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            when {
                                today.percent != null ->
                                    stringResource(
                                        R.string.people_attendance_present,
                                        number.format(today.present),
                                        number.format(today.expected)
                                    )
                                !dashboard.workingDay -> stringResource(R.string.people_attendance_non_working)
                                else -> stringResource(R.string.people_attendance_none_expected)
                            },
                            style = DashboardText.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        attendance.changeVsLastWeek?.let { ChangeChip(it) }
                    }
                    if (attendance.trend.isNotEmpty()) TrendBars(attendance.trend)
                }
            }
        }
    }
}

/** The attendance percentage, larger than the other figures, as the design draws it. */
private val AttendanceFigure = DashboardText.bigFigure.copy(fontSize = 32.sp, lineHeight = 36.sp)

/** "↑ 3% vs. last week" in green, "↓ 2% vs. last week" in red. TalkBack hears it in percentage points. */
@Composable
private fun ChangeChip(points: Double) {
    val colors = EchnoTheme.colors
    val text = stringResource(R.string.people_attendance_vs_last_week, formatPoints(points))
    val shown = formatPoints(points)
    val description =
        when {
            shown == "0" -> stringResource(R.string.people_attendance_same)
            points > 0 -> stringResource(R.string.people_attendance_up, shown)
            else -> stringResource(R.string.people_attendance_down, shown)
        }
    val modifier = Modifier.clearAndSetSemantics { contentDescription = description }
    when {
        shown == "0" -> FigureChip(text, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant, modifier)
        points > 0 -> FigureChip(text, colors.success, colors.successContainer, modifier, up = true)
        else -> FigureChip(text, colors.danger, colors.dangerContainer, modifier, up = false)
    }
}

/**
 * One bar per working day, as tall as its percentage, oldest first and fading in towards today. A day without
 * a figure gets a grey stub. TalkBack reads the days and their figures.
 */
@Composable
private fun TrendBars(days: List<AttendanceDay>) {
    val green = EchnoTheme.colors.success
    val stub = MaterialTheme.colorScheme.surfaceVariant
    val weekday = DateTimeFormatter.ofPattern("EEE", LocalConfiguration.current.locales[0])
    val spoken =
        days.map { day ->
            val name = day.date?.format(weekday).orEmpty()
            day.percent?.let { stringResource(R.string.people_attendance_trend_day, name, formatPercent(it)) }
                ?: stringResource(R.string.people_attendance_trend_day_none, name)
        }
    val description = stringResource(R.string.people_attendance_trend_description, days.size, spoken.joinToString(", "))
    Row(
        Modifier.size(width = 72.dp, height = 64.dp).clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        days.forEachIndexed { index, day ->
            val percent = day.percent
            val fraction = ((percent ?: 0.0) / 100).toFloat().coerceIn(0.08f, 1f)
            val color = if (percent == null) stub else green.copy(alpha = 0.35f + 0.65f * (index + 1) / days.size)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(fraction)
                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                    .background(color)
            )
        }
    }
}

// Leave requests

/**
 * The newest leave requests that matter to the user, each with who, what, when and where it stands:
 * everyone's for a role that reads all leave, otherwise those waiting for their decision, or their own.
 * "View All" opens the leave list.
 */
@Composable
internal fun LeaveRequestsCard(feed: Stat<LeaveFeed>, onViewAll: () -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val source = (feed as? Stat.Ready)?.value?.source
    WhiteCard(modifier) {
        Column(Modifier.padding(bottom = 6.dp)) {
            SectionTitle(
                stringResource(leaveTitle(source)),
                modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 6.dp),
                action = stringResource(R.string.people_leave_view_all),
                onAction = onViewAll,
                style = DashboardText.cardTitle
            )
            when (feed) {
                Stat.Loading -> SectionLoading(height = 120.dp)
                Stat.NoAccess -> CardNote(stringResource(R.string.people_leave_no_access))
                is Stat.Failed -> {
                    CardNote(stringResource(R.string.people_leave_error_title) + ". " + stringResource(feed.error.messageRes()))
                    Text(
                        stringResource(R.string.action_retry),
                        modifier =
                        Modifier
                            .padding(horizontal = 6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClick = onRetry)
                            .heightIn(min = 40.dp)
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        style = DashboardText.link,
                        color = EchnoTheme.colors.info
                    )
                }
                is Stat.Ready -> {
                    val requests = feed.value.requests
                    if (requests.isEmpty()) {
                        CardNote(stringResource(leaveEmpty(feed.value.source)))
                    } else {
                        requests.forEachIndexed { index, request ->
                            if (index > 0) {
                                HorizontalDivider(
                                    Modifier.padding(start = 62.dp, end = 14.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                            LeaveRequestRow(request, mine = feed.value.source is LeaveSource.Mine)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Initials, the person, the type and dates, and the status pill. One's own requests lead with the type
 * instead, beside its icon, and say how many days.
 */
@Composable
internal fun LeaveRequestRow(request: LeaveRequest, mine: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .heightIn(min = 56.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val type = request.leaveType ?: stringResource(R.string.people_leave_type_unknown)
        if (mine) {
            IconTile(leaveTypeIcon(type, null), EchnoTheme.colors.infoContainer, EchnoTheme.colors.info, size = 36.dp, iconSize = 20.dp)
        } else {
            InitialsAvatar(request.employeeName)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (mine) type else request.employeeName,
                style = DashboardText.bodyStrong,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val detail =
                if (mine) {
                    val days = request.totalDays?.let { daysText(it) }
                    listOfNotNull(dateRange(request.startDate, request.endDate), days).joinToString(" · ")
                } else {
                    leaveDetail(request)
                }
            if (detail.isNotEmpty()) {
                Text(detail, style = DashboardText.small, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
        }
        request.status?.let { status ->
            val (text, container) = status.colors()
            FigureChip(stringResource(status.labelRes()), text, container)
        }
    }
}

private fun leaveTitle(source: LeaveSource?): Int = when (source) {
    null, is LeaveSource.Organization -> R.string.people_leave_title_all
    LeaveSource.AwaitingMe -> R.string.people_leave_title_awaiting
    is LeaveSource.Mine -> R.string.people_leave_title_mine
}

internal fun leaveEmpty(source: LeaveSource): Int = when (source) {
    is LeaveSource.Organization -> R.string.people_leave_empty_all
    LeaveSource.AwaitingMe -> R.string.people_leave_empty_awaiting
    is LeaveSource.Mine -> R.string.people_leave_empty_mine
}

// Leave balance

/**
 * The user's own leave this year, one row per policy: its icon, the days used of those they are entitled
 * to (the year's quota and what was carried over), and a navy bar. Someone with no employee record has no
 * balance, and is told so.
 */
@Composable
internal fun LeaveBalanceCard(balances: Stat<List<LeaveBalance>>, modifier: Modifier = Modifier) {
    WhiteCard(modifier) {
        Column(
            Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.semantics(mergeDescendants = true) { heading() }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(R.string.people_balance_title),
                    modifier = Modifier.alignByBaseline(),
                    style = DashboardText.cardTitle,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    stringResource(R.string.people_balance_this_year),
                    modifier = Modifier.alignByBaseline(),
                    style = DashboardText.small,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            when (balances) {
                Stat.Loading -> SectionLoading(height = 120.dp)
                Stat.NoAccess -> BalanceNote(stringResource(R.string.people_balance_no_record))
                is Stat.Failed -> BalanceNote(stringResource(R.string.people_balance_error, stringResource(balances.error.messageRes())))
                is Stat.Ready ->
                    if (balances.value.isEmpty()) {
                        BalanceNote(stringResource(R.string.people_balance_empty))
                    } else {
                        balances.value.forEach { BalanceRow(it) }
                    }
            }
        }
    }
}

@Composable
private fun BalanceNote(text: String) {
    Text(text, style = DashboardText.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun BalanceRow(balance: LeaveBalance) {
    val used = formatDays(balance.used)
    val entitled = formatDays(balance.entitled)
    val description = stringResource(R.string.people_balance_description, balance.leaveType, used, entitled)
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painterResource(leaveTypeIcon(balance.leaveType, balance.code)),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    balance.leaveType,
                    modifier = Modifier.weight(1f),
                    style = DashboardText.body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    stringResource(R.string.people_balance_value, used, entitled),
                    style = DashboardText.small,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            FillBar(balance.usedPercent, MaterialTheme.colorScheme.primary, height = 7.dp)
        }
    }
}

/** A card's bold title, read as a heading. */
@Composable
private fun CardHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.semantics { heading() },
        style = DashboardText.cardTitle,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

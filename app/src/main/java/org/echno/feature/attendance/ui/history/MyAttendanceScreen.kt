package org.echno.feature.attendance.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import java.text.DecimalFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import org.echno.R
import org.echno.core.designsystem.component.EmptyState
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.PrimaryButton
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.ui.Stat
import org.echno.core.ui.messageRes
import org.echno.feature.attendance.domain.CalendarDay
import org.echno.feature.attendance.domain.DayState
import org.echno.feature.attendance.domain.Decision
import org.echno.feature.attendance.domain.MonthSummary
import org.echno.feature.attendance.ui.colors
import org.echno.feature.attendance.ui.labelRes
import org.echno.feature.attendance.ui.mark.RetryNote
import org.echno.feature.attendance.ui.mark.SmallSpinner
import org.echno.feature.attendance.ui.mark.longDate

@Composable
fun MyAttendanceScreen(
    onBack: () -> Unit,
    onRequestCorrection: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MyAttendanceViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumedOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // The first time is the opening load; after that, coming back from a request reads the month again.
            if (resumedOnce) viewModel.reload() else resumedOnce = true
        }
    }
    MyAttendanceContent(
        uiState = uiState,
        onBack = onBack,
        onRetry = viewModel::retry,
        onPreviousMonth = viewModel::previousMonth,
        onNextMonth = viewModel::nextMonth,
        onRequestCorrection = onRequestCorrection,
        modifier = modifier
    )
}

/**
 * The user's month: a switcher, the month in figures, then the days in a calendar, each tinted by what it
 * needs. Tapping a day says more about it, and offers a correction where one can still be asked for.
 */
@Composable
fun MyAttendanceContent(
    uiState: MyAttendanceUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onRequestCorrection: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenHeader(
                stringResource(R.string.attendance_my_title),
                modifier = Modifier.widthIn(max = MaxWidth),
                subtitle = stringResource(R.string.attendance_my_subtitle),
                onBack = onBack
            )
            val problem = uiState.problem
            when {
                problem != null ->
                    ErrorState(
                        title = stringResource(R.string.attendance_history_error),
                        message = stringResource(problem.messageRes()),
                        onRetry = onRetry
                    )
                uiState.noEmployee ->
                    EmptyState(title = stringResource(R.string.attendance_no_employee), modifier = Modifier.navigationBarsPadding())
                else ->
                    Column(
                        Modifier
                            .widthIn(max = MaxWidth)
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        MonthSwitcher(uiState, onPreviousMonth, onNextMonth)
                        SummaryGrid(uiState.summary, onRetry)
                        when (val days = uiState.days) {
                            Stat.Loading -> SmallSpinner()
                            Stat.NoAccess ->
                                Text(stringResource(R.string.attendance_no_access), style = MaterialTheme.typography.bodyMedium)
                            is Stat.Failed -> RetryNote(stringResource(days.error.messageRes()), onRetry)
                            is Stat.Ready -> MonthGrid(uiState, days.value, onSelect = { shown = it.date.toString() })
                        }
                    }
            }
        }
    }
    val day = (uiState.days as? Stat.Ready)?.value?.firstOrNull { it.date.toString() == shown }
    if (day != null) {
        DaySheet(
            day,
            onRequestCorrection = {
                shown = null
                onRequestCorrection(day.date)
            },
            onDismiss = { shown = null }
        )
    }
}

/** "‹ December 2026 ›"; the next month only up to this one. */
@Composable
private fun MonthSwitcher(uiState: MyAttendanceUiState, onPrevious: () -> Unit, onNext: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious) {
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = stringResource(R.string.attendance_month_previous),
                modifier = Modifier.rotate(180f)
            )
        }
        Text(
            uiState.month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)),
            modifier = Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        IconButton(onClick = onNext, enabled = uiState.canGoForward) {
            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = stringResource(R.string.attendance_month_next))
        }
    }
}

/** Present, absent, late, leave, the attendance rate and the hours, three across. */
@Composable
private fun SummaryGrid(summary: Stat<MonthSummary>, onRetry: () -> Unit) {
    when (summary) {
        Stat.Loading -> SmallSpinner()
        Stat.NoAccess -> Unit
        is Stat.Failed -> RetryNote(stringResource(summary.error.messageRes()), onRetry)
        is Stat.Ready -> {
            val value = summary.value
            val decimal = DecimalFormat("0.#")
            val figures =
                listOf(
                    R.string.attendance_summary_present to value.presentDays?.toString(),
                    R.string.attendance_summary_absent to value.absentDays?.toString(),
                    R.string.attendance_summary_late to value.lateDays?.toString(),
                    R.string.attendance_summary_leave to value.leaveDays?.toString(),
                    R.string.attendance_summary_rate to
                        value.attendancePercent?.let { stringResource(R.string.attendance_percent, decimal.format(it)) },
                    R.string.attendance_summary_hours to value.hoursWorked?.let { decimal.format(it) }
                )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                figures.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (label, figure) -> Figure(stringResource(label), figure, Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: String?, modifier: Modifier) {
    Surface(
        modifier.semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(value ?: stringResource(R.string.people_value_missing), style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/** The month's days in weeks, starting on the device's first day of the week. Each day is tinted by its state. */
@Composable
private fun MonthGrid(uiState: MyAttendanceUiState, days: List<CalendarDay>, onSelect: (CalendarDay) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val firstDayOfWeek = WeekFields.of(locale).firstDayOfWeek
    val weekdays = (0 until 7).map { firstDayOfWeek.plus(it.toLong()) }
    val byDate = days.associateBy { it.date }
    val first = uiState.month.atDay(1)
    val leading = (first.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    val cells = List(leading) { null } + (1..uiState.month.lengthOfMonth()).map { uiState.month.atDay(it) }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest, border = cardBorder()) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.clearAndSetSemantics {}) {
                weekdays.forEach { weekday ->
                    Text(
                        weekday.getDisplayName(TextStyle.NARROW, locale),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
            cells.chunked(7).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { date -> DayCell(date, date?.let { byDate[it] }, onSelect, Modifier.weight(1f)) }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate?, day: CalendarDay?, onSelect: (CalendarDay) -> Unit, modifier: Modifier) {
    if (date == null) {
        Spacer(modifier.aspectRatio(1f))
        return
    }
    val (tint, container) = day?.state.colors()
    val description =
        stringResource(
            R.string.attendance_day_description,
            date.format(longDate()),
            day?.state?.let { stringResource(it.labelRes()) } ?: ""
        )
    Surface(
        onClick = { day?.let(onSelect) },
        modifier = modifier.aspectRatio(1f).semantics { contentDescription = description },
        enabled = day != null,
        shape = CircleShape,
        color = container,
        contentColor = tint
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
    }
}

/** One day: what it is, the project, a rejected correction's reason, and Request a Correction where allowed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaySheet(day: CalendarDay, onRequestCorrection: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                day.date.format(longDate()),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium
            )
            day.state?.let { Text(stringResource(it.labelRes()), style = MaterialTheme.typography.bodyLarge) }
            listOfNotNull(day.projectName, day.leaveType).forEach {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (day.correctionStatus == Decision.Rejected && day.rejectionReason != null) {
                Text(stringResource(R.string.attendance_day_rejected, day.rejectionReason), style = MaterialTheme.typography.bodyMedium)
            }
            if (day.actionable && (day.state == DayState.Missing || day.state == DayState.Incomplete)) {
                PrimaryButton(
                    stringResource(R.string.attendance_day_request),
                    onClick = onRequestCorrection,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private val MaxWidth = 640.dp

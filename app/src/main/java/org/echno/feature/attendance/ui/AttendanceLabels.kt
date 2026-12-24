package org.echno.feature.attendance.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import java.text.DecimalFormat
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import org.echno.R
import org.echno.core.designsystem.component.TagTone
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.network.AppError
import org.echno.core.ui.messageRes
import org.echno.feature.attendance.domain.AttendanceStatus
import org.echno.feature.attendance.domain.ClockEventType
import org.echno.feature.attendance.domain.DayState

// Words, colours and formats the attendance screens share.

/** "Check-in", "Start Break": the punch as an action. */
@StringRes
internal fun ClockEventType.actionRes(): Int = when (this) {
    ClockEventType.CheckIn -> R.string.attendance_event_check_in
    ClockEventType.BreakStart -> R.string.attendance_event_break_start
    ClockEventType.BreakEnd -> R.string.attendance_event_break_end
    ClockEventType.CheckOut -> R.string.attendance_event_check_out
}

/** "Checked in", "Break started": the punch once done. */
@StringRes
internal fun ClockEventType.doneRes(): Int = when (this) {
    ClockEventType.CheckIn -> R.string.attendance_done_check_in
    ClockEventType.BreakStart -> R.string.attendance_done_break_start
    ClockEventType.BreakEnd -> R.string.attendance_done_break_end
    ClockEventType.CheckOut -> R.string.attendance_done_check_out
}

@DrawableRes
internal fun ClockEventType.iconRes(): Int = when (this) {
    ClockEventType.CheckIn -> R.drawable.ic_check_in
    ClockEventType.BreakStart, ClockEventType.BreakEnd -> R.drawable.ic_break
    ClockEventType.CheckOut -> R.drawable.ic_sign_out
}

@StringRes
internal fun AttendanceStatus.labelRes(): Int = when (this) {
    AttendanceStatus.Present -> R.string.attendance_status_present
    AttendanceStatus.HalfDay -> R.string.attendance_status_half_day
    AttendanceStatus.Absent -> R.string.attendance_status_absent
    AttendanceStatus.Leave -> R.string.attendance_status_leave
    AttendanceStatus.WeeklyOff -> R.string.attendance_status_weekly_off
    AttendanceStatus.Holiday -> R.string.attendance_status_holiday
    AttendanceStatus.Late -> R.string.attendance_status_late
    AttendanceStatus.EarlyCheckout -> R.string.attendance_status_early
    AttendanceStatus.Overtime -> R.string.attendance_status_overtime
    AttendanceStatus.PendingRegularization -> R.string.attendance_status_in_progress
}

/** Worked (green), worked short or late (amber), not worked (red), not a working day (grey), under way (blue). */
internal fun AttendanceStatus.tone(): TagTone = when (this) {
    AttendanceStatus.Present, AttendanceStatus.Overtime -> TagTone.Success
    AttendanceStatus.HalfDay, AttendanceStatus.Late, AttendanceStatus.EarlyCheckout -> TagTone.Warning
    AttendanceStatus.Absent -> TagTone.Danger
    AttendanceStatus.Leave, AttendanceStatus.WeeklyOff, AttendanceStatus.Holiday -> TagTone.Neutral
    AttendanceStatus.PendingRegularization -> TagTone.Info
}

@StringRes
internal fun DayState.labelRes(): Int = when (this) {
    DayState.Complete -> R.string.attendance_day_complete
    DayState.Incomplete -> R.string.attendance_day_incomplete
    DayState.Missing -> R.string.attendance_day_missing
    DayState.Pending -> R.string.attendance_day_pending
    DayState.Corrected -> R.string.attendance_day_corrected
    DayState.Leave -> R.string.attendance_day_leave
    DayState.LeavePending -> R.string.attendance_day_leave_pending
    DayState.NonWorking -> R.string.attendance_day_non_working
    DayState.Future -> R.string.attendance_day_future
}

/** The tint of a day in the month: done green, needing a fix red or amber, waiting blue, the rest grey. */
@Composable
internal fun DayState?.colors(): Pair<Color, Color> {
    val colors = EchnoTheme.colors
    return when (this) {
        DayState.Complete, DayState.Corrected -> colors.success to colors.successContainer
        DayState.Missing -> colors.danger to colors.dangerContainer
        DayState.Incomplete -> colors.amberText to colors.warningContainer
        DayState.Pending, DayState.LeavePending -> colors.info to colors.infoContainer
        DayState.Leave -> colors.violet to colors.violetContainer
        DayState.NonWorking, DayState.Future, null ->
            MaterialTheme.colorScheme.onSurfaceVariant to MaterialTheme.colorScheme.surfaceVariant
    }
}

/** "09:02" or "9:02 AM", as the device's language writes a time. */
internal fun formatTime(time: LocalTime, locale: Locale = Locale.getDefault()): String =
    time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))

internal fun formatTime(time: LocalDateTime): String = formatTime(time.toLocalTime())

/** "7h 45m" for worked minutes. */
@Composable
internal fun durationText(minutes: Int): String = stringResource(R.string.attendance_hours_minutes, minutes / 60, minutes % 60)

/** "120 m", or "2.4 km" from a kilometre on. */
@Composable
internal fun distanceText(meters: Double): String = if (meters < 1000) {
    stringResource(R.string.attendance_meters, DecimalFormat("0").format(meters))
} else {
    stringResource(R.string.attendance_kilometers, DecimalFormat("0.#").format(meters / 1000))
}

/** A coordinate to four decimals, about eleven metres: "10.2170". */
internal fun formatCoordinate(value: Double): String = DecimalFormat("0.0000").format(value)

/**
 * The backend's own words for a refusal when it gave them ("A photo is required…", "No attendance settings
 * are configured…"), else the app's. Marking depends on setup an admin does (settings, shifts), and only
 * the backend's words say which piece is missing.
 */
@Composable
internal fun AppError.explained(): String {
    val detail =
        when (this) {
            is AppError.Validation -> detail
            is AppError.Conflict -> detail
            is AppError.Forbidden -> detail
            is AppError.NotFound -> detail
            else -> null
        }
    return detail?.trim()?.takeIf { it.isNotEmpty() } ?: stringResource(messageRes())
}

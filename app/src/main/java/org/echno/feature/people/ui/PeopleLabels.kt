package org.echno.feature.people.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.DecimalFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import org.echno.R
import org.echno.core.designsystem.component.TagTone
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.feature.people.domain.Department
import org.echno.feature.people.domain.EmployeeStatus
import org.echno.feature.people.domain.LeaveRequest
import org.echno.feature.people.domain.LeaveStatus

// Words, colours and formats the People screens share.

@StringRes
internal fun EmployeeStatus.labelRes(): Int = when (this) {
    EmployeeStatus.Active -> R.string.people_status_active
    EmployeeStatus.Probation -> R.string.people_status_probation
    EmployeeStatus.OnLeave -> R.string.people_status_on_leave
    EmployeeStatus.Suspended -> R.string.people_status_suspended
    EmployeeStatus.Inactive -> R.string.people_status_inactive
    EmployeeStatus.Resigned -> R.string.people_status_resigned
    EmployeeStatus.Terminated -> R.string.people_status_terminated
}

/** Working (green), working but not settled or away (amber), stopped (red), gone (grey). */
internal fun EmployeeStatus.tone(): TagTone = when (this) {
    EmployeeStatus.Active -> TagTone.Success
    EmployeeStatus.Probation, EmployeeStatus.OnLeave -> TagTone.Warning
    EmployeeStatus.Suspended, EmployeeStatus.Terminated -> TagTone.Danger
    EmployeeStatus.Inactive, EmployeeStatus.Resigned -> TagTone.Neutral
}

@StringRes
internal fun Department.labelRes(): Int = when (this) {
    Department.Engineering -> R.string.people_department_engineering
    Department.Construction -> R.string.people_department_construction
    Department.Safety -> R.string.people_department_safety
    Department.Quality -> R.string.people_department_quality
    Department.Administration -> R.string.people_department_administration
    Department.HumanResources -> R.string.people_department_human_resources
    Department.Finance -> R.string.people_department_finance
    Department.Procurement -> R.string.people_department_procurement
    Department.Planning -> R.string.people_department_planning
    Department.Maintenance -> R.string.people_department_maintenance
    Department.Security -> R.string.people_department_security
    Department.Operations -> R.string.people_department_operations
    Department.It -> R.string.people_department_it
    Department.Legal -> R.string.people_department_legal
    Department.Marketing -> R.string.people_department_marketing
}

/** A stored department in words ("humanResources" as "Human Resources"); one the app doesn't know as it is. */
@Composable
internal fun departmentText(department: String): String = Department.of(department)?.let { stringResource(it.labelRes()) } ?: department

/** "Site Engineer · Construction": the job and the department, or whichever is known. */
@Composable
internal fun jobText(designation: String?, department: String?): String? =
    listOfNotNull(designation, department?.let { departmentText(it) }).joinToString(" · ").ifEmpty { null }

@StringRes
internal fun LeaveStatus.labelRes(): Int = when (this) {
    LeaveStatus.Draft -> R.string.people_leave_status_draft
    LeaveStatus.Pending -> R.string.people_leave_status_pending
    LeaveStatus.Approved -> R.string.people_leave_status_approved
    LeaveStatus.Rejected -> R.string.people_leave_status_rejected
    LeaveStatus.Cancelled -> R.string.people_leave_status_cancelled
    LeaveStatus.Withdrawn -> R.string.people_leave_status_withdrawn
}

/** Waiting (amber), approved (green), rejected (red), or out of the way (grey). */
internal fun LeaveStatus.tone(): TagTone = when (this) {
    LeaveStatus.Pending -> TagTone.Warning
    LeaveStatus.Approved -> TagTone.Success
    LeaveStatus.Rejected -> TagTone.Danger
    LeaveStatus.Draft, LeaveStatus.Cancelled, LeaveStatus.Withdrawn -> TagTone.Neutral
}

/** The text and pale tint of a leave status pill: Pending amber, Approved green, Rejected red, the rest grey. */
@Composable
internal fun LeaveStatus.colors(): Pair<Color, Color> {
    val colors = EchnoTheme.colors
    return when (this) {
        LeaveStatus.Pending -> colors.amberText to colors.warningContainer
        LeaveStatus.Approved -> colors.success to colors.successContainer
        LeaveStatus.Rejected -> colors.danger to colors.dangerContainer
        LeaveStatus.Draft, LeaveStatus.Cancelled, LeaveStatus.Withdrawn ->
            MaterialTheme.colorScheme.onSurfaceVariant to MaterialTheme.colorScheme.surfaceVariant
    }
}

/** "Annual Leave · 16 – 18 Oct": the type and the dates, or whichever is known. */
@Composable
internal fun leaveDetail(request: LeaveRequest): String {
    val type = request.leaveType ?: stringResource(R.string.people_leave_type_unknown)
    val dates = dateRange(request.startDate, request.endDate) ?: return type
    return stringResource(R.string.people_leave_detail, type, dates)
}

/** "3 days", "1.5 days". */
@Composable
internal fun daysText(days: Double): String = pluralStringResource(R.plurals.people_leave_days, if (days == 1.0) 1 else 2, formatDays(days))

/**
 * "16 Oct" for one day, "16 – 18 Oct" within a month, "28 Oct – 2 Nov" within a year, and with the years
 * when it spans two. Null when neither date is known.
 */
internal fun dateRange(start: LocalDate?, end: LocalDate?, locale: Locale = Locale.getDefault()): String? {
    val dayMonth = DateTimeFormatter.ofPattern("d MMM", locale)
    val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    return when {
        start == null -> end?.format(dayMonth)
        end == null || end == start -> start.format(dayMonth)
        start.year != end.year -> "${start.format(dayMonthYear)} – ${end.format(dayMonthYear)}"
        start.month == end.month -> "${start.dayOfMonth} – ${end.format(dayMonth)}"
        else -> "${start.format(dayMonth)} – ${end.format(dayMonth)}"
    }
}

/** Days as the leave screens write them: whole days plain ("18"), half days with one decimal ("1.5"). */
internal fun formatDays(days: Double): String = DecimalFormat("0.#").format(days)

/** A percentage to one decimal, dropping ".0": "87", "84.2". */
internal fun formatPercent(value: Double): String = DecimalFormat("0.#").format(value)

/** A change in percentage points, without its sign (the arrow says which way): "3", "2.4". */
internal fun formatPoints(value: Double): String = DecimalFormat("0.#").format(abs(value))

/** The icon for a leave type, by its name or code: sick leave a heart, parental leave people, the rest a calendar. */
@DrawableRes
internal fun leaveTypeIcon(name: String, code: String?): Int {
    val text = (name + " " + code.orEmpty()).lowercase(Locale.ROOT)
    return when {
        "sick" in text || "medical" in text -> R.drawable.ic_heart
        "patern" in text -> R.drawable.ic_people
        "matern" in text -> R.drawable.ic_account
        else -> R.drawable.ic_calendar
    }
}

/** "RK" in a pale circle, for a person in a list. TalkBack skips it: the name is read beside it. */
@Composable
internal fun InitialsAvatar(name: String, size: Dp = 36.dp, style: TextStyle = MaterialTheme.typography.labelMedium) {
    Surface(
        modifier = Modifier.size(size).clearAndSetSemantics {},
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Box(contentAlignment = Alignment.Center) { Text(personInitials(name), style = style, maxLines = 1) }
    }
}

/** Up to two initials from a name; one from an email address; "?" when there is nothing to take them from. */
internal fun personInitials(name: String): String = name.split(' ', '.', '_', '-', '@')
    .filter { it.isNotBlank() }
    .let { words -> if ('@' in name) words.take(1) else words.take(2) }
    .joinToString("") { it.first().uppercase() }
    .ifEmpty { "?" }

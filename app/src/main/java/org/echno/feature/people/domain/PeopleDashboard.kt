package org.echno.feature.people.domain

import java.time.LocalDate

/** What the dashboard's figures cover, from the caller's role. */
enum class DashboardScope {
    /** Everyone in the organization. */
    Organization,

    /** A project manager: the people on, and the attendance at, their own projects. Headcount isn't theirs to see. */
    AssignedProjects,

    /** No people figures: only the caller's own leave approvals. */
    None
}

/**
 * The People dashboard for one [date]. A section the user's role doesn't cover is null. [workingDay] is
 * false on a weekly off or a holiday, when attendance has no percentage.
 */
data class PeopleDashboard(
    val date: LocalDate?,
    val workingDay: Boolean,
    val scope: DashboardScope,
    val headcount: Headcount?,
    val onSite: OnSite?,
    val attendance: Attendance?,
    /** Leave requests waiting for the user's decision. */
    val pendingLeaveApprovals: Long
)

/**
 * Employees in the active, probation or on-leave status who had joined by the date. [onLeave] have approved
 * leave on the date, [onHalfDayLeave] of them for half of it; [onLeaveStatus] are on extended leave set by HR.
 */
data class Headcount(val total: Int, val active: Int, val probation: Int, val onLeaveStatus: Int, val onLeave: Int, val onHalfDayLeave: Int)

/**
 * [onSite]: clocked in on site and not yet out. [present]: clocked in at all today. [outsideGeofence]:
 * present, but every clock-in was away from the project's site.
 */
data class OnSite(val onSite: Int, val present: Int, val outsideGeofence: Int)

/**
 * Attendance on the date, against the same weekday a week before. [changeVsLastWeek] is in percentage
 * points; null when either day has no percentage. [trend] is the last five working days, oldest first.
 */
data class Attendance(val today: AttendanceDay, val lastWeek: AttendanceDay?, val changeVsLastWeek: Double?, val trend: List<AttendanceDay>)

/**
 * One day: [present] people clocked in, of [expected] (the headcount less those on full-day leave).
 * [percent] is null on a non-working day or when nobody was expected.
 */
data class AttendanceDay(val date: LocalDate?, val percent: Double?, val present: Int, val expected: Int) {
    /** Expected but not clocked in (yet): not checked in today, absent on a past day. */
    val notCheckedIn: Int get() = (expected - present).coerceAtLeast(0)
}

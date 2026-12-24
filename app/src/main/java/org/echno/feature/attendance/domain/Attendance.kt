package org.echno.feature.attendance.domain

import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** The punches of a working day, in the order the backend accepts them. */
enum class ClockEventType(val apiValue: String) {
    CheckIn("MORNING_CLOCK_IN"),
    BreakStart("LUNCH_BREAK_START"),
    BreakEnd("LUNCH_BREAK_END"),
    CheckOut("EVENING_CLOCK_OUT")
}

/** How the backend rates a day. */
enum class AttendanceStatus(val apiValue: String) {
    Present("PRESENT"),
    HalfDay("HALF_DAY"),
    Absent("ABSENT"),
    Leave("LEAVE"),
    WeeklyOff("WEEKLY_OFF"),
    Holiday("HOLIDAY"),
    Late("LATE"),
    EarlyCheckout("EARLY_CHECKOUT"),
    Overtime("OVERTIME"),

    /** Checked in but the day isn't complete yet, or it needs correcting. A day in progress reads this. */
    PendingRegularization("PENDING_REGULARIZATION")
}

/** Where a decision stands: on a day held for being off site, or on a correction request. */
enum class Decision(val apiValue: String) {
    Pending("PENDING"),
    Approved("APPROVED"),
    Rejected("REJECTED")
}

/**
 * One punch. [withinSite] is null when the backend didn't measure it (no site set for the project, or a
 * supervisor marked it). [distanceMeters] is how far from the site it was taken.
 */
data class ClockEvent(
    val type: ClockEventType,
    val time: LocalDateTime?,
    val withinSite: Boolean?,
    val distanceMeters: Double?,
    val offSiteReason: String?,
    /** Who marked it, when someone else did. */
    val recordedBy: String?,
    val corrected: Boolean
)

/** One employee's day at one project. */
data class AttendanceDay(
    val id: Long,
    val employeeId: Long?,
    val employeeName: String,
    val date: LocalDate?,
    val projectId: Long?,
    val projectName: String?,
    val status: AttendanceStatus?,
    /** Oldest first. */
    val events: List<ClockEvent>,
    val workMinutes: Int?,
    val breakMinutes: Int?,
    val late: Boolean,
    val leftEarly: Boolean,
    /** Where the decision on a day with a punch away from the site stands; null when every punch was on site. */
    val offSiteDecision: Decision?
) {
    fun timeOf(type: ClockEventType): LocalDateTime? = events.lastOrNull { it.type == type }?.time

    /**
     * What can be punched next on this day, given what has been. Breaks only where [breaksAllowed]. A day without
     * a punch is one the backend marked absent before anyone checked in: a check-in replaces it.
     */
    fun nextEvents(breaksAllowed: Boolean): List<ClockEventType> {
        val done = events.mapTo(HashSet()) { it.type }
        return when {
            done.isEmpty() -> listOf(ClockEventType.CheckIn)
            ClockEventType.CheckOut in done -> emptyList()
            ClockEventType.BreakStart in done && ClockEventType.BreakEnd !in done -> listOf(ClockEventType.BreakEnd)
            ClockEventType.BreakEnd in done || !breaksAllowed -> listOf(ClockEventType.CheckOut)
            else -> listOf(ClockEventType.BreakStart, ClockEventType.CheckOut)
        }
    }
}

/** One page of days; [isLast] when there are no more. */
data class AttendancePage(val days: List<AttendanceDay>, val isLast: Boolean, val totalCount: Long)

/**
 * What a project asks of a punch. Unknown (the user's role can't read the settings) reads as
 * [Unknown]: everything optional, breaks offered, and the backend has the last word.
 */
data class AttendanceRules(
    val photoOnCheckIn: Boolean,
    val photoOnCheckOut: Boolean,
    val locationRequired: Boolean,
    val siteRadiusMeters: Int?,
    val breaksAllowed: Boolean,
    val selfCorrectionAllowed: Boolean
) {
    companion object {
        val Unknown =
            AttendanceRules(
                photoOnCheckIn = false,
                photoOnCheckOut = false,
                locationRequired = false,
                siteRadiusMeters = null,
                breaksAllowed = true,
                selfCorrectionAllowed = true
            )
    }
}

/** Where the device is, as the location service reported it. [accuracyMeters] is the radius of doubt. */
data class DeviceLocation(val latitude: Double, val longitude: Double, val accuracyMeters: Double?, val altitude: Double?)

/**
 * One punch to record. [attendanceId] names the open day for anything after the check-in. [offSiteReason]
 * is sent only once the backend has said the punch is away from the site.
 */
data class Punch(
    val type: ClockEventType,
    val employeeId: Long,
    val projectId: Long,
    val attendanceId: Long?,
    val time: LocalDateTime,
    val location: DeviceLocation?,
    val photo: File?,
    val remarks: String?,
    val offSiteReason: String?
)

/** What became of a punch. */
sealed interface PunchOutcome {
    data class Recorded(val day: AttendanceDay) : PunchOutcome

    /** Taken [distanceMeters] from a site of [radiusMeters]: the backend wants a reason before it records it. */
    data class ReasonNeeded(val distanceMeters: Double?, val radiusMeters: Int?) : PunchOutcome
}

/** A request to correct a past day: when the person arrived and, if they did, left. */
data class CorrectionRequest(
    val employeeId: Long,
    val projectId: Long,
    val date: LocalDate,
    val clockIn: LocalTime,
    val clockOut: LocalTime?,
    val reason: String
)

/** What the month's calendar shows for a day. */
enum class DayState(val apiValue: String) {
    Complete("COMPLETE"),
    Incomplete("INCOMPLETE"),
    Missing("MISSING"),
    Pending("PENDING"),
    Corrected("REGULARIZED"),
    Leave("LEAVE"),
    LeavePending("LEAVE_PENDING"),
    NonWorking("NON_WORKING"),
    Future("FUTURE")
}

/** One day of the month's calendar. [actionable] when the employee can still ask to correct it. */
data class CalendarDay(
    val date: LocalDate,
    val state: DayState?,
    val actionable: Boolean,
    val projectId: Long?,
    val projectName: String?,
    val leaveType: String?,
    val correctionStatus: Decision?,
    val rejectionReason: String?
)

/** A month in figures. Missing figures are null. */
data class MonthSummary(
    val workingDays: Int?,
    val presentDays: Int?,
    val absentDays: Int?,
    val halfDays: Int?,
    val lateDays: Int?,
    val leaveDays: Int?,
    val attendancePercent: Double?,
    val hoursWorked: Double?,
    val overtimeHours: Double?
)

/** A correction request waiting for a decision, with the day it is for when that could be read. */
data class Correction(
    val id: Long,
    val requestedBy: String?,
    val requestedAt: LocalDateTime?,
    val reason: String?,
    val missing: List<ClockEventType>,
    val day: AttendanceDay?
)

/** One page of correction requests. */
data class CorrectionPage(val corrections: List<Correction>, val isLast: Boolean, val totalCount: Long)

/** Someone on a project's team, to mark attendance for. */
data class TeamMember(val id: Long, val name: String, val designation: String?)

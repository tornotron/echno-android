package org.echno.feature.attendance.data.dto

import kotlinx.serialization.Serializable

// The backend's JSON for attendance. Every field the backend may leave out is nullable; enums stay
// strings so a value added on the server is skipped rather than failing the screen.

/**
 * The backend's `AttendanceResponseDto`: one employee's day at one project, with its clock events. Shift,
 * session minutes, regularizations and movements aren't shown, so they are skipped.
 */
@Serializable
data class AttendanceDto(
    val id: Long,
    val employeeId: Long? = null,
    val employeeName: String? = null,
    val attendanceDate: String? = null,
    val projectId: Long? = null,
    val projectName: String? = null,
    val status: String? = null,
    val clockEvents: List<ClockEventDto>? = null,
    val totalWorkMinutes: Int? = null,
    val breakDurationMinutes: Int? = null,
    val isLateArrival: Boolean? = null,
    val isEarlyCheckout: Boolean? = null,
    val isOvertime: Boolean? = null,
    val approvalStatus: String? = null,
    val requiresGeofenceApproval: Boolean? = null,
    val remarks: String? = null
)

/** One punch on a day: what it was, when, and how it sat against the project's site. */
@Serializable
data class ClockEventDto(
    val id: Long? = null,
    val eventType: String? = null,
    val eventTimestamp: String? = null,
    val isWithinGeofence: Boolean? = null,
    val distanceFromProject: Double? = null,
    val geofenceRadiusMeters: Int? = null,
    val geofenceExceptionReason: String? = null,
    val recordedById: Long? = null,
    val recordedByName: String? = null,
    val remarks: String? = null,
    val isRegularized: Boolean? = null
)

/**
 * The `data` part of `POST /api/v1/attendance/check-in`. [eventTimestamp] is the site's wall-clock time
 * with no offset (`2026-12-23T09:02:00`): the backend refuses one with an offset.
 */
@Serializable
data class CheckInRequestDto(
    val employeeId: Long,
    val projectId: Long,
    val eventTimestamp: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val gpsAccuracy: Double? = null,
    val altitude: Double? = null,
    val devicePlatform: String? = null,
    val remarks: String? = null,
    val geofenceExceptionReason: String? = null
)

/** The `data` part of `POST /api/v1/attendance/clock-event`: a break or the check-out on an open day. */
@Serializable
data class ClockEventRequestDto(
    val attendanceId: Long,
    val eventType: String,
    val eventTimestamp: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val gpsAccuracy: Double? = null,
    val altitude: Double? = null,
    val devicePlatform: String? = null,
    val remarks: String? = null,
    val geofenceExceptionReason: String? = null
)

/**
 * The parts of a project's attendance settings (or the organization's, when the project has none) that
 * change what Mark Attendance asks for. [checkInOutCycles] of 2 or more allows a lunch break.
 */
@Serializable
data class AttendanceSettingsDto(
    val checkInOutCycles: Int? = null,
    val photoRequiredOnCheckIn: Boolean? = null,
    val photoRequiredOnCheckOut: Boolean? = null,
    val geolocationRequired: Boolean? = null,
    val geofenceRadiusMeters: Int? = null,
    val allowSelfRegularization: Boolean? = null
)

/** `POST /api/v1/attendance-regularizations/request-by-date`: correct a past day. Times are `HH:mm:ss`. */
@Serializable
data class RegularizationByDateDto(
    val employeeId: Long,
    val projectId: Long,
    val attendanceDate: String,
    val reason: String,
    val clockInTime: String,
    val clockOutTime: String? = null
)

/** A request to correct a day's attendance, and where it stands. */
@Serializable
data class RegularizationDto(
    val id: Long,
    val attendanceId: Long? = null,
    val missingEvents: List<String>? = null,
    val reason: String? = null,
    val status: String? = null,
    val requestedBy: String? = null,
    val requestedById: Long? = null,
    val requestedAt: String? = null,
    val rejectionReason: String? = null
)

/** One day of `GET /api/v1/attendance-regularizations/calendar`: what the day needs, and whether the employee can act. */
@Serializable
data class CalendarDayDto(
    val date: String? = null,
    val state: String? = null,
    val actionable: Boolean = false,
    val attendanceId: Long? = null,
    val projectId: Long? = null,
    val projectName: String? = null,
    val leaveType: String? = null,
    val regularizationId: Long? = null,
    val regularizationStatus: String? = null,
    val rejectionReason: String? = null
)

/** `GET /api/v1/attendance/summary/{employeeId}`: one employee's month in counts and hours. */
@Serializable
data class AttendanceSummaryDto(
    val totalWorkingDays: Int? = null,
    val presentDays: Int? = null,
    val absentDays: Int? = null,
    val halfDays: Int? = null,
    val lateDays: Int? = null,
    val leaveDays: Int? = null,
    val attendancePercentage: Double? = null,
    val totalHoursWorked: Double? = null,
    val totalOvertimeHours: Double? = null
)

/** The `{"count": n}` of a queue. */
@Serializable
data class AttendanceCountDto(val count: Long = 0)

/** The decision on a day held because a punch was away from the site. */
@Serializable
data class AttendanceApprovalDto(val approvalStatus: String, val remarks: String? = null)

/** The decision on a correction request; a rejection carries its reason. */
@Serializable
data class RegularizationActionDto(val status: String, val rejectionReason: String? = null)

/** An employee on a project's team, as `GET /api/v1/project/{id}/employees` lists them. */
@Serializable
data class TeamMemberDto(val id: Long, val employeeName: String? = null, val emailAddress: String? = null, val designation: String? = null)

/** What the backend adds to a 422 for a punch away from the site without a reason. */
@Serializable
data class OffSiteProblemDto(
    val title: String? = null,
    val detail: String? = null,
    val distanceMeters: Double? = null,
    val geofenceRadiusMeters: Int? = null
)

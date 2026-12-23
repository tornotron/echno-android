package org.echno.feature.people.data.dto

import kotlinx.serialization.Serializable

// The backend's JSON for the People module. Every field the backend may leave out is nullable; enums
// stay strings so a value added on the server is skipped rather than failing the screen.

/**
 * `GET /api/v1/people/dashboard`: the figures for one date. A section the caller may not see carries
 * only `"access": "DENIED"`. [scope] is `ORGANIZATION`, `ASSIGNED_PROJECTS` (a project manager: on site
 * and attendance for their projects only, headcount denied) or `NONE`.
 */
@Serializable
data class PeopleDashboardDto(
    val date: String? = null,
    val workingDay: Boolean = true,
    val scope: String? = null,
    val headcount: HeadcountSectionDto? = null,
    val onSite: OnSiteSectionDto? = null,
    val attendance: AttendanceSectionDto? = null,
    val pendingLeaveApprovals: PendingApprovalsSectionDto? = null
)

/** Employees in the active, probation or onLeave status who had joined by the date. */
@Serializable
data class HeadcountSectionDto(
    val access: String? = null,
    val total: Int? = null,
    val active: Int? = null,
    val probation: Int? = null,
    val onLeaveStatus: Int? = null,
    val onLeave: Int? = null,
    val onHalfDayLeave: Int? = null
)

/** Who is on site (clocked in on site and not yet out), who is present, and who clocked in off site. */
@Serializable
data class OnSiteSectionDto(val access: String? = null, val onSite: Int? = null, val present: Int? = null, val outsideGeofence: Int? = null)

/** The date's attendance, the same weekday a week earlier, and the last five working days. */
@Serializable
data class AttendanceSectionDto(
    val access: String? = null,
    val today: AttendanceDayDto? = null,
    val lastWeek: AttendanceDayDto? = null,
    val vsLastWeek: Double? = null,
    val trend: List<AttendanceDayDto>? = null
)

/** [percent] is present over expected, to one decimal; null on a non-working day or when nobody was expected. */
@Serializable
data class AttendanceDayDto(val date: String? = null, val percent: Double? = null, val present: Int = 0, val expected: Int = 0)

/** Leave requests waiting for the caller's decision. Always granted: it is the caller's own queue. */
@Serializable
data class PendingApprovalsSectionDto(val access: String? = null, val count: Long? = null)

/**
 * `GET /api/v1/access/web/current-user-access`: the caller's membership in the selected organization and
 * every permission they hold (`team:invite`), each with the scopes it covers (`ALL`, `ASSIGNED_PROJECTS`,
 * `RELATED`, `OWN`). Permissions held only on one project are left out: People asks about the organization.
 */
@Serializable
data class CurrentUserAccessDto(
    val organizationId: Long? = null,
    val employeeId: Long? = null,
    val grants: Map<String, List<String>> = emptyMap()
)

/**
 * The backend's `LeaveRequestDto`, as the lists return it. The approval trail, handover and attachments
 * aren't shown, so they are skipped.
 */
@Serializable
data class LeaveRequestDto(
    val id: Long,
    val requestNumber: String? = null,
    val employeeId: Long? = null,
    val employeeName: String? = null,
    val department: String? = null,
    val leavePolicy: LeavePolicyDto? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val startHalfDayType: String? = null,
    val endHalfDayType: String? = null,
    val totalDays: Double? = null,
    val status: String? = null,
    val currentApproverName: String? = null,
    val createdAt: String? = null
)

/** The policy a request or balance is under, condensed. */
@Serializable
data class LeavePolicyDto(
    val id: Long? = null,
    val leaveTypeCode: String? = null,
    val leaveTypeName: String? = null,
    val annualQuota: Double? = null
)

/** `GET /api/v1/leave-balances/employee/{id}/summary`: one employee's balances for a year. */
@Serializable
data class LeaveBalanceSummaryDto(val year: Int? = null, val balances: List<LeaveBalanceDto> = emptyList())

/** A balance under one policy. Nulls are read as zero: the backend writes every figure on the balances it creates. */
@Serializable
data class LeaveBalanceDto(
    val id: Long? = null,
    val leavePolicy: LeavePolicyDto? = null,
    val used: Double? = null,
    val pending: Double? = null,
    val available: Double? = null,
    val carryForwardFromPrevious: Double? = null
)

/**
 * The backend's `EmployeeDto`. Attachments, certifications and the CV aren't shown, so they are skipped.
 * [salary] is only written for a caller who administers personnel, or the employee themself.
 */
@Serializable
data class EmployeeDto(
    val id: Long,
    val employeeId: String? = null,
    val employeeName: String? = null,
    val designation: String? = null,
    val department: String? = null,
    val status: String? = null,
    val emailAddress: String? = null,
    val phoneNumber: String? = null,
    val joiningDate: String? = null,
    val managerId: Long? = null,
    val managerName: String? = null,
    val gender: String? = null,
    val bloodGroup: String? = null,
    val qualification: String? = null,
    val experience: Int? = null,
    val skills: List<String>? = null,
    val profilePictureUrl: String? = null
)

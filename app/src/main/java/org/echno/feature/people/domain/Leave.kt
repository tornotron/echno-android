package org.echno.feature.people.domain

import java.time.LocalDate

/** Where a backend leave status stands. */
enum class LeaveStatus(val apiValue: String) {
    Draft("DRAFT"),
    Pending("PENDING_APPROVAL"),
    Approved("APPROVED"),
    Rejected("REJECTED"),
    Cancelled("CANCELLED"),
    Withdrawn("WITHDRAWN")
}

/** Which leave requests a list shows. */
sealed interface LeaveSource {
    /** Everyone's in the organization, for those whose role reads all leave. */
    data class Organization(val organizationId: Long) : LeaveSource

    /** Those waiting for the user's decision. */
    data object AwaitingMe : LeaveSource

    /** The user's own. */
    data class Mine(val employeeId: Long) : LeaveSource
}

/**
 * A leave request as a list shows it. [startHalf] / [endHalf] when the first or last day is only half
 * taken. Details the backend left out are null.
 */
data class LeaveRequest(
    val id: Long,
    val employeeName: String,
    val leaveType: String?,
    val startDate: LocalDate?,
    val endDate: LocalDate?,
    val startHalf: Boolean,
    val endHalf: Boolean,
    val totalDays: Double?,
    val status: LeaveStatus?,
    /** Who has to decide next, while it waits. */
    val approverName: String?
)

/** One page of leave requests; [isLast] when there are no more. */
data class LeaveRequestPage(val requests: List<LeaveRequest>, val isLast: Boolean, val totalCount: Long)

/**
 * The user's balance under one leave policy this year: [used] of [entitled] days (the year's quota and what
 * was carried over), [pending] in requests not yet decided. [code] is the policy's short code ("SL").
 */
data class LeaveBalance(val leaveType: String, val code: String?, val used: Double, val pending: Double, val entitled: Double) {
    /** How much of the entitlement is used, from 0 to 100. */
    val usedPercent: Int get() = if (entitled <= 0.0) 0 else (used / entitled * 100).toInt().coerceIn(0, 100)
}

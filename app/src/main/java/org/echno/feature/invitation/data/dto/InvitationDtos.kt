package org.echno.feature.invitation.data.dto

import kotlinx.serialization.Serializable

/** `POST /api/v1/invitations/web`. A null is left out of the body. */
@Serializable
data class InvitationRequestDto(val email: String, val roles: List<InvitationRoleDto>, val employee: InvitedEmployeeDto)

/** [projectId] is null for a role across the organization. */
@Serializable
data class InvitationRoleDto(val roleId: String, val projectId: Long? = null)

/** The job the person gets. Read and sent. [joiningDate] is a date-time without a zone (`2026-01-15T00:00:00`). */
@Serializable
data class InvitedEmployeeDto(
    val designation: String? = null,
    val department: String? = null,
    val joiningDate: String? = null,
    val employeeId: String? = null,
    val salary: Double? = null,
    val managerId: Long? = null,
    val shiftTimingId: Long? = null,
    val status: String? = null
)

/**
 * An invitation and where it stands. The times are UTC instants. [emailDelivery] is `PENDING`, `SENT`, `FAILED`
 * or `SKIPPED`, and absent when the identity provider sends the email itself.
 */
@Serializable
data class InvitationDto(
    val id: String,
    val email: String? = null,
    val status: String? = null,
    val expiresAt: String? = null,
    val sentAt: String? = null,
    val acceptedAt: String? = null,
    val employee: InvitedEmployeeDto? = null,
    val emailDelivery: String? = null
)

/** A role the caller may give in an invitation. */
@Serializable
data class AssignableRoleDto(
    val id: String,
    val name: String? = null,
    val description: String? = null,
    val organizationWideOnly: Boolean = false
)

/** The times are `09:00:00`. */
@Serializable
data class ShiftTimingDto(val id: Long, val shiftName: String? = null, val startTime: String? = null, val endTime: String? = null)

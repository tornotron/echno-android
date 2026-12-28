package org.echno.feature.invitation.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.echno.feature.people.domain.EmployeeStatus
import org.echno.feature.roles.domain.HeldRole

/** Where an invitation stands, as the backend's `InvitationStage` names it. */
enum class InvitationStatus(val apiValue: String) {
    Pending("PENDING"),
    Accepted("ACCEPTED"),

    /** Someone accepted it with another email address, so nobody was added. */
    AcceptedByAnotherAddress("ACCEPTED_BY_ANOTHER_ADDRESS"),
    Expired("EXPIRED"),
    Revoked("REVOKED")
}

/** An invitation by email to join the organization. Details the backend left out are null. */
data class Invitation(
    val id: String,
    val email: String,
    val status: InvitationStatus?,
    val designation: String?,
    val department: String?,
    val expiresAt: Instant?,
    /** When the email went out; null while it waits to go. */
    val sentAt: Instant?,
    val acceptedAt: Instant?,
    /** The email couldn't be delivered. */
    val emailFailed: Boolean
) {
    /** A pending one is sent again as it is; an expired one gets a new link and a new expiry. */
    val canResend: Boolean get() = status == InvitationStatus.Pending || status == InvitationStatus.Expired

    /** An expired link has already stopped working, so only a pending one is worth taking back. */
    val canRevoke: Boolean get() = status == InvitationStatus.Pending
}

/** One page of invitations, newest first; [isLast] when there are no more. */
data class InvitationPage(val invitations: List<Invitation>, val isLast: Boolean)

/**
 * Someone to invite, and the job they will have. Their name and phone aren't asked for: those come from their
 * own account once they accept.
 */
data class NewInvitation(
    val email: String,
    val designation: String,
    val department: String,
    /** Null only while the organization has no active employee to report to. */
    val managerId: Long?,
    val joiningDate: LocalDate,
    val employeeCode: String?,
    val shiftId: Long?,
    val status: EmployeeStatus,
    val salary: Double?,
    /** On top of the role every active employee holds. */
    val roles: List<HeldRole>
)

/** A work shift someone can be put on. */
data class Shift(val id: Long, val name: String, val start: LocalTime?, val end: LocalTime?)

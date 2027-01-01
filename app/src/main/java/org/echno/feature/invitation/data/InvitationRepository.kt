package org.echno.feature.invitation.data

import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import javax.inject.Inject
import org.echno.core.network.ApiResult
import org.echno.core.network.safeApiCall
import org.echno.feature.invitation.data.dto.AssignableRoleDto
import org.echno.feature.invitation.data.dto.InvitationDto
import org.echno.feature.invitation.data.dto.InvitationRequestDto
import org.echno.feature.invitation.data.dto.InvitationRoleDto
import org.echno.feature.invitation.data.dto.InvitedEmployeeDto
import org.echno.feature.invitation.data.dto.ShiftTimingDto
import org.echno.feature.invitation.domain.Invitation
import org.echno.feature.invitation.domain.InvitationPage
import org.echno.feature.invitation.domain.InvitationStatus
import org.echno.feature.invitation.domain.NewInvitation
import org.echno.feature.invitation.domain.Shift
import org.echno.feature.roles.domain.AssignableRole

interface InvitationRepository {
    /** Invites someone by email. They become an employee when they accept, not now. */
    suspend fun invite(invitation: NewInvitation): ApiResult<Invitation>

    /** One page of the organization's invitations, newest first. [page] is zero-based. */
    suspend fun getInvitations(page: Int, pageSize: Int): ApiResult<InvitationPage>

    /** Sends the email again; an expired invitation is renewed. Gives the invitation as it now stands. */
    suspend fun resend(id: String): ApiResult<Invitation>

    /** Stops the link working. Gives the invitation as it now stands. */
    suspend fun revoke(id: String): ApiResult<Invitation>

    /** Every role the user may give in an invitation, by name. Needs no access to Roles & Permissions. */
    suspend fun getAssignableRoles(): ApiResult<List<AssignableRole>>

    /** The organization's shifts, by name. */
    suspend fun getShifts(): ApiResult<List<Shift>>
}

class DefaultInvitationRepository @Inject constructor(private val api: InvitationApi) : InvitationRepository {
    override suspend fun invite(invitation: NewInvitation): ApiResult<Invitation> =
        safeApiCall { api.invite(invitation.toRequest()).toDomain() }

    override suspend fun getInvitations(page: Int, pageSize: Int): ApiResult<InvitationPage> = safeApiCall {
        val invitations = api.getInvitations(page, pageSize)
        // The answer doesn't say whether it is the last page; one that isn't full must be.
        InvitationPage(invitations.map { it.toDomain() }, isLast = invitations.size < pageSize)
    }

    override suspend fun resend(id: String): ApiResult<Invitation> = safeApiCall { api.resend(id).toDomain() }

    override suspend fun revoke(id: String): ApiResult<Invitation> = safeApiCall { api.revoke(id).toDomain() }

    override suspend fun getAssignableRoles(): ApiResult<List<AssignableRole>> = safeApiCall {
        val roles = mutableListOf<AssignableRole>()
        for (pageNo in 0 until ROLE_MAX_PAGES) {
            val page = api.getAssignableRoles(pageNo, ROLE_PAGE_SIZE)
            page.content.mapTo(roles) { it.toDomain() }
            if (page.isLast) break
        }
        roles.distinctBy { it.id }
    }

    override suspend fun getShifts(): ApiResult<List<Shift>> =
        safeApiCall { api.getShifts().map { it.toDomain() }.sortedBy { it.name.lowercase() } }

    private companion object {
        const val ROLE_PAGE_SIZE = 100

        /** Stops a server that never says "last". */
        const val ROLE_MAX_PAGES = 20
    }
}

private fun NewInvitation.toRequest() = InvitationRequestDto(
    email = email,
    roles = roles.map { InvitationRoleDto(it.roleId, it.projectId) },
    employee =
    InvitedEmployeeDto(
        designation = designation,
        department = department,
        joiningDate = joiningDate.atStartOfDay().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
        employeeId = employeeCode,
        salary = salary,
        managerId = managerId,
        shiftTimingId = shiftId,
        status = status.apiValue
    )
)

internal fun InvitationDto.toDomain() = Invitation(
    id = id,
    email = email.orEmpty(),
    status = InvitationStatus.entries.firstOrNull { it.apiValue == status },
    designation = employee?.designation.orBlankNull(),
    department = employee?.department.orBlankNull(),
    expiresAt = expiresAt.toInstantOrNull(),
    sentAt = sentAt.toInstantOrNull(),
    acceptedAt = acceptedAt.toInstantOrNull(),
    emailFailed = emailDelivery == "FAILED"
)

private fun AssignableRoleDto.toDomain() = AssignableRole(
    id = id,
    name = name.orBlankNull() ?: id,
    description = description.orBlankNull(),
    organizationWideOnly = organizationWideOnly
)

private fun ShiftTimingDto.toDomain() =
    Shift(id = id, name = shiftName.orBlankNull() ?: "#$id", start = startTime.toTimeOrNull(), end = endTime.toTimeOrNull())

private fun String?.orBlankNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

private fun String?.toInstantOrNull(): Instant? = parseOrNull { Instant.parse(it) }

private fun String?.toTimeOrNull(): LocalTime? = parseOrNull { LocalTime.parse(it) }

/** Lenient like the other mappers: a value the app can't read is left out rather than failing the screen. */
private fun <T> String?.parseOrNull(parse: (String) -> T): T? {
    val text = orBlankNull() ?: return null
    return try {
        parse(text)
    } catch (e: DateTimeParseException) {
        null
    }
}

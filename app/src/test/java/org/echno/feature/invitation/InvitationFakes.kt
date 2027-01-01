package org.echno.feature.invitation

import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.feature.invitation.data.InvitationRepository
import org.echno.feature.invitation.domain.Invitation
import org.echno.feature.invitation.domain.InvitationPage
import org.echno.feature.invitation.domain.InvitationStatus
import org.echno.feature.invitation.domain.NewInvitation
import org.echno.feature.invitation.domain.Shift
import org.echno.feature.roles.domain.AssignableRole

/** Answers with whatever the test set, and records what was asked. */
class FakeInvitationRepository : InvitationRepository {
    var inviteResult: ApiResult<Invitation> = ApiResult.Success(invitation("new"))

    /** Pages of invitations by page number; a page not set fails. */
    val pages = mutableMapOf<Int, ApiResult<InvitationPage>>()
    var resendResult: ApiResult<Invitation> = ApiResult.Failure(AppError.Network)
    var revokeResult: ApiResult<Invitation> = ApiResult.Failure(AppError.Network)
    var assignableRoles: ApiResult<List<AssignableRole>> = ApiResult.Success(emptyList())
    var shifts: ApiResult<List<Shift>> = ApiResult.Success(emptyList())

    val invited = mutableListOf<NewInvitation>()
    val pageRequests = mutableListOf<Int>()

    override suspend fun invite(invitation: NewInvitation): ApiResult<Invitation> {
        invited += invitation
        return inviteResult
    }

    override suspend fun getInvitations(page: Int, pageSize: Int): ApiResult<InvitationPage> {
        pageRequests += page
        return pages[page] ?: ApiResult.Failure(AppError.Network)
    }

    override suspend fun resend(id: String): ApiResult<Invitation> = resendResult

    override suspend fun revoke(id: String): ApiResult<Invitation> = revokeResult

    override suspend fun getAssignableRoles(): ApiResult<List<AssignableRole>> = assignableRoles

    override suspend fun getShifts(): ApiResult<List<Shift>> = shifts
}

fun invitation(id: String, status: InvitationStatus = InvitationStatus.Pending) = Invitation(
    id = id,
    email = "$id@example.com",
    status = status,
    designation = null,
    department = null,
    expiresAt = null,
    sentAt = null,
    acceptedAt = null,
    emailFailed = false
)

fun invitationPage(vararg ids: String, isLast: Boolean = true) = ApiResult.Success(InvitationPage(ids.map { invitation(it) }, isLast))

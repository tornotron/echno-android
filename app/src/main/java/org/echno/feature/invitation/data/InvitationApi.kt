package org.echno.feature.invitation.data

import org.echno.core.network.dto.PageDto
import org.echno.feature.invitation.data.dto.AssignableRoleDto
import org.echno.feature.invitation.data.dto.InvitationDto
import org.echno.feature.invitation.data.dto.InvitationRequestDto
import org.echno.feature.invitation.data.dto.ShiftTimingDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Invitations by email to join the organization. The paths say "web" but there are no others. All need
 * `team:invite` across the organization. Runs after an organization is chosen: `OrganizationInterceptor`
 * adds `X-Organization-Id`.
 */
interface InvitationApi {
    /**
     * Records the invitation; the email goes out shortly after, so a mail problem doesn't fail this call. 409
     * when the address is already an employee here or has an open invitation, 403 for the caller's own address
     * or a role they may not give.
     */
    @POST("api/v1/invitations/web")
    suspend fun invite(@Body request: InvitationRequestDto): InvitationDto

    /** Newest first, without a total or a "last" flag. */
    @GET("api/v1/invitations/web")
    suspend fun getInvitations(@Query("pageNo") pageNo: Int, @Query("pageSize") pageSize: Int): List<InvitationDto>

    /**
     * The roles the caller may give in an invitation, by name, without the one every employee holds. Unlike
     * `access/web/roles` it doesn't need `access:read`. The same rule checks the roles when one is sent.
     */
    @GET("api/v1/invitations/web/assignable-roles")
    suspend fun getAssignableRoles(@Query("pageNo") pageNo: Int, @Query("pageSize") pageSize: Int): PageDto<AssignableRoleDto>

    /** Sends the same link again. An expired invitation gets a new link and expiry instead. */
    @POST("api/v1/invitations/web/{id}/resend")
    suspend fun resend(@Path("id") id: String): InvitationDto

    /** Stops the link working. */
    @POST("api/v1/invitations/web/{id}/revoke")
    suspend fun revoke(@Path("id") id: String): InvitationDto

    @GET("api/v1/shift-timings")
    suspend fun getShifts(): List<ShiftTimingDto>
}

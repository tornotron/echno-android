package org.echno.feature.home.data

import kotlinx.serialization.json.JsonElement
import org.echno.core.network.dto.PageDto
import org.echno.feature.home.data.dto.CountDto
import org.echno.feature.home.data.dto.IssueStatsDto
import org.echno.feature.home.data.dto.ProjectSummaryDto
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * The figures the Home dashboard reads. The backend has no dashboard endpoint, so each figure comes
 * from the endpoint that owns it, and the ones that only count ask for as little as they can (a page
 * of one, a count). Runs after an organization is chosen: `OrganizationInterceptor` adds `X-Organization-Id`.
 */
interface HomeApi {
    /**
     * The organization's projects as summaries, newest first, with each team's size. The path says
     * "web" but it is the only listing that carries the team size without loading every project's
     * tasks and attachments; it takes the same membership check as the mobile listing.
     * [pageSize] is clamped by the backend to 500.
     */
    @GET("api/v1/project/web/summary")
    suspend fun getProjectSummaries(@Query("pageNo") pageNo: Int, @Query("pageSize") pageSize: Int): PageDto<ProjectSummaryDto>

    /**
     * Issue counts per status, for the whole organization or one project. The path says "web" but it
     * is the only issue count there is; the mobile path has no issue listing at all.
     */
    @GET("api/v1/issues/web/stats")
    suspend fun getIssueStats(@Query("projectId") projectId: Long?): IssueStatsDto

    /** The signed-in user's unread notifications. 403 when they have no employee record, so no inbox. */
    @GET("api/v1/notifications/unread-count")
    suspend fun getUnreadNotificationCount(): CountDto

    /** Leave requests waiting on the signed-in user's decision. 403 when they have no employee record. */
    @GET("api/v1/leave-requests/pending-approvals/count")
    suspend fun getPendingLeaveApprovalCount(): CountDto

    /** Attendance records waiting on the signed-in user's approval. */
    @GET("api/v1/attendance/pending-approvals/count")
    suspend fun getPendingAttendanceApprovalCount(): CountDto

    /**
     * Asset documents (insurance, permits, fitness certificates) that have lapsed or lapse within
     * [withinDays]. Only the number is shown, so the documents are read as raw JSON and counted.
     */
    @GET("api/v1/assets/documents/expiring")
    suspend fun getExpiringAssetDocuments(@Query("withinDays") withinDays: Int): List<JsonElement>

    /**
     * Goods received notes whose received date falls in the range, both ISO date-times. Only the total
     * is read, so one row is asked for. Store keepers, project managers and admins only (403 otherwise).
     */
    @GET("api/v1/grns/date-range")
    suspend fun getGrnsInRange(
        @Query("startDate") startDate: String,
        @Query("endDate") endDate: String,
        @Query("pageNo") pageNo: Int = 0,
        @Query("pageSize") pageSize: Int = 1
    ): PageDto<JsonElement>
}

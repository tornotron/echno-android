package org.echno.feature.people.data

import org.echno.core.network.dto.PageDto
import org.echno.feature.people.data.dto.CurrentUserAccessDto
import org.echno.feature.people.data.dto.EmployeeDto
import org.echno.feature.people.data.dto.LeaveBalanceSummaryDto
import org.echno.feature.people.data.dto.LeaveRequestDto
import org.echno.feature.people.data.dto.PeopleDashboardDto
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * What the People module reads: the dashboard, who the user is in the organization and what they may
 * do, leave requests and balances, and employees. Runs after an organization is chosen:
 * `OrganizationInterceptor` adds `X-Organization-Id`.
 */
interface PeopleApi {
    /**
     * Headcount, on site, attendance and the caller's pending leave approvals for today in the
     * attendance time zone. Any member may call it; a section their role can't see comes back denied.
     */
    @GET("api/v1/people/dashboard")
    suspend fun getDashboard(): PeopleDashboardDto

    /**
     * The caller's employee record in the organization and the permissions they hold. The path says
     * "web" but it is the only place the app can learn either; it takes the same membership check as
     * the mobile paths. For deciding what to offer only: every endpoint checks again.
     */
    @GET("api/v1/access/web/current-user-access")
    suspend fun getCurrentUserAccess(): CurrentUserAccessDto

    /** Every leave request in the organization, newest first. Needs `leave:read` across the organization. */
    @GET("api/v1/leave-requests/organization-id/{organizationId}")
    suspend fun getOrganizationLeaveRequests(
        @Path("organizationId") organizationId: Long,
        @Query("pageNo") pageNo: Int,
        @Query("pageSize") pageSize: Int
    ): PageDto<LeaveRequestDto>

    /** Leave requests waiting for the caller's decision, newest first. Empty for someone who approves nothing. */
    @GET("api/v1/leave-requests/pending-approvals")
    suspend fun getPendingLeaveApprovals(@Query("pageNo") pageNo: Int, @Query("pageSize") pageSize: Int): PageDto<LeaveRequestDto>

    /** The caller's own leave requests, newest first. [employeeId] must be the caller's own. */
    @GET("api/v1/leave-requests/employee-id/{employeeId}")
    suspend fun getEmployeeLeaveRequests(
        @Path("employeeId") employeeId: Long,
        @Query("pageNo") pageNo: Int,
        @Query("pageSize") pageSize: Int
    ): PageDto<LeaveRequestDto>

    /** An employee's balance under each leave policy for [year]. */
    @GET("api/v1/leave-balances/employee/{employeeId}/summary")
    suspend fun getLeaveBalanceSummary(@Path("employeeId") employeeId: Long, @Query("year") year: Int): LeaveBalanceSummaryDto

    /**
     * Employees by name, filtered by a search on the name and by status. The path says "web" but the
     * mobile listing takes no filters; it takes the same guard (`team:read` across the organization).
     * [pageSize] is clamped by the backend to 500.
     */
    @GET("api/v1/employee/web/paginated")
    suspend fun getEmployees(
        @Query("pageNo") pageNo: Int,
        @Query("pageSize") pageSize: Int,
        @Query("search") search: String?,
        @Query("status") status: String?
    ): PageDto<EmployeeDto>

    /** One employee, readable by themself and by those whose role covers them. */
    @GET("api/v1/employee/{id}")
    suspend fun getEmployee(@Path("id") id: Long): EmployeeDto
}

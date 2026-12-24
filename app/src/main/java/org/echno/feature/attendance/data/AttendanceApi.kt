package org.echno.feature.attendance.data

import okhttp3.MultipartBody
import okhttp3.RequestBody
import org.echno.core.network.dto.PageDto
import org.echno.feature.attendance.data.dto.AttendanceApprovalDto
import org.echno.feature.attendance.data.dto.AttendanceCountDto
import org.echno.feature.attendance.data.dto.AttendanceDto
import org.echno.feature.attendance.data.dto.AttendanceSettingsDto
import org.echno.feature.attendance.data.dto.AttendanceSummaryDto
import org.echno.feature.attendance.data.dto.CalendarDayDto
import org.echno.feature.attendance.data.dto.RegularizationActionDto
import org.echno.feature.attendance.data.dto.RegularizationByDateDto
import org.echno.feature.attendance.data.dto.RegularizationDto
import org.echno.feature.attendance.data.dto.TeamMemberDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Attendance: marking a day, correcting past days, a month's calendar and summary, the approval queues and a
 * project's day. Runs after an organization is chosen: `OrganizationInterceptor` adds `X-Organization-Id`.
 */
interface AttendanceApi {
    /** An employee's days between two dates, inclusive, latest first. Their own, or one their role covers. */
    @GET("api/v1/attendance/employee/{employeeId}")
    suspend fun getEmployeeAttendance(
        @Path("employeeId") employeeId: Long,
        @Query("startDate") startDate: String,
        @Query("endDate") endDate: String,
        @Query("pageNo") pageNo: Int = 0,
        @Query("pageSize") pageSize: Int = 20
    ): PageDto<AttendanceDto>

    /**
     * Opens a day with the morning check-in. [data] is a [org.echno.feature.attendance.data.dto.CheckInRequestDto]
     * as JSON; [photo] is the site photo, in the part the backend names `photoUrl`.
     */
    @Multipart
    @POST("api/v1/attendance/check-in")
    suspend fun checkIn(@Part("data") data: RequestBody, @Part photo: MultipartBody.Part?): AttendanceDto

    /** Adds a break or the check-out to an open day. [data] is a [org.echno.feature.attendance.data.dto.ClockEventRequestDto]. */
    @Multipart
    @POST("api/v1/attendance/clock-event")
    suspend fun recordClockEvent(@Part("data") data: RequestBody, @Part photo: MultipartBody.Part?): AttendanceDto

    /** A project's attendance rules, or the organization's when it has none. Needs `working-time:read`. */
    @GET("api/v1/attendance-settings/project/{projectId}")
    suspend fun getProjectSettings(@Path("projectId") projectId: Long): AttendanceSettingsDto

    /** The employees on a project's team, by name. */
    @GET("api/v1/project/{projectId}/employees")
    suspend fun getProjectTeam(
        @Path("projectId") projectId: Long,
        @Query("pageNo") pageNo: Int = 0,
        @Query("pageSize") pageSize: Int = 500
    ): PageDto<TeamMemberDto>

    /** Asks to correct a past day; the requested times reach the record only once approved. */
    @POST("api/v1/attendance-regularizations/request-by-date")
    suspend fun requestByDate(@Body request: RegularizationByDateDto): RegularizationDto

    /** Every day of a month for one employee, with what the day needs. */
    @GET("api/v1/attendance-regularizations/calendar")
    suspend fun getCalendar(
        @Query("employeeId") employeeId: Long,
        @Query("year") year: Int,
        @Query("month") month: Int
    ): List<CalendarDayDto>

    /** One employee's month in counts and hours. [month] is 1 to 12. */
    @GET("api/v1/attendance/summary/{employeeId}")
    suspend fun getSummary(@Path("employeeId") employeeId: Long, @Query("month") month: Int, @Query("year") year: Int): AttendanceSummaryDto

    /** Days held because a punch was away from the site, that the caller may decide. Never their own. */
    @GET("api/v1/attendance/pending-approvals")
    suspend fun getOffSiteApprovals(@Query("pageNo") pageNo: Int, @Query("pageSize") pageSize: Int): PageDto<AttendanceDto>

    @GET("api/v1/attendance/pending-approvals/count")
    suspend fun getOffSiteApprovalCount(): AttendanceCountDto

    @POST("api/v1/attendance/{id}/approve")
    suspend fun decideOffSite(@Path("id") id: Long, @Body decision: AttendanceApprovalDto): AttendanceDto

    /** Correction requests waiting for a decision, latest first. */
    @GET("api/v1/attendance-regularizations/pending")
    suspend fun getPendingCorrections(@Query("pageNo") pageNo: Int, @Query("pageSize") pageSize: Int): PageDto<RegularizationDto>

    @POST("api/v1/attendance-regularizations/{id}/process")
    suspend fun decideCorrection(@Path("id") id: Long, @Body decision: RegularizationActionDto): RegularizationDto

    /** One day's record, for a correction request that names only its id. */
    @GET("api/v1/attendance/{id}")
    suspend fun getAttendance(@Path("id") id: Long): AttendanceDto

    /** A project's attendance for one date, by employee name. Needs `team:read` across the organization. */
    @GET("api/v1/attendance/project/{projectId}")
    suspend fun getProjectAttendance(
        @Path("projectId") projectId: Long,
        @Query("date") date: String,
        @Query("pageNo") pageNo: Int,
        @Query("pageSize") pageSize: Int
    ): PageDto<AttendanceDto>
}

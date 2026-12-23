package org.echno.feature.people.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeParseException
import javax.inject.Inject
import org.echno.core.network.ApiResult
import org.echno.core.network.dto.PageDto
import org.echno.core.network.safeApiCall
import org.echno.feature.people.data.dto.AttendanceDayDto
import org.echno.feature.people.data.dto.AttendanceSectionDto
import org.echno.feature.people.data.dto.CurrentUserAccessDto
import org.echno.feature.people.data.dto.EmployeeDto
import org.echno.feature.people.data.dto.HeadcountSectionDto
import org.echno.feature.people.data.dto.LeaveBalanceDto
import org.echno.feature.people.data.dto.LeaveRequestDto
import org.echno.feature.people.data.dto.OnSiteSectionDto
import org.echno.feature.people.data.dto.PeopleDashboardDto
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.Attendance
import org.echno.feature.people.domain.AttendanceDay
import org.echno.feature.people.domain.DashboardScope
import org.echno.feature.people.domain.Employee
import org.echno.feature.people.domain.EmployeeDetail
import org.echno.feature.people.domain.EmployeePage
import org.echno.feature.people.domain.EmployeeStatus
import org.echno.feature.people.domain.Headcount
import org.echno.feature.people.domain.LeaveBalance
import org.echno.feature.people.domain.LeaveRequest
import org.echno.feature.people.domain.LeaveRequestPage
import org.echno.feature.people.domain.LeaveSource
import org.echno.feature.people.domain.LeaveStatus
import org.echno.feature.people.domain.OnSite
import org.echno.feature.people.domain.PeopleAccess
import org.echno.feature.people.domain.PeopleDashboard

interface PeopleRepository {
    /** Today's figures for the selected organization, each section only as far as the user's role reaches. */
    suspend fun getDashboard(): ApiResult<PeopleDashboard>

    /** The user's employee record in the selected organization and what they may do there. */
    suspend fun getAccess(): ApiResult<PeopleAccess>

    /** One page of leave requests from [source], newest first. [page] is zero-based. */
    suspend fun getLeaveRequests(source: LeaveSource, page: Int, pageSize: Int): ApiResult<LeaveRequestPage>

    /** An employee's balance under each leave policy in [year]. */
    suspend fun getLeaveBalances(employeeId: Long, year: Int): ApiResult<List<LeaveBalance>>

    /** One page of employees by name, narrowed by a [search] on the name and a [status]. [page] is zero-based. */
    suspend fun getEmployees(page: Int, pageSize: Int, search: String?, status: EmployeeStatus?): ApiResult<EmployeePage>

    suspend fun getEmployee(id: Long): ApiResult<EmployeeDetail>
}

class DefaultPeopleRepository @Inject constructor(private val api: PeopleApi) : PeopleRepository {
    override suspend fun getDashboard(): ApiResult<PeopleDashboard> = safeApiCall { api.getDashboard().toDomain() }

    override suspend fun getAccess(): ApiResult<PeopleAccess> = safeApiCall { api.getCurrentUserAccess().toDomain() }

    override suspend fun getLeaveRequests(source: LeaveSource, page: Int, pageSize: Int): ApiResult<LeaveRequestPage> = safeApiCall {
        val result =
            when (source) {
                is LeaveSource.Organization -> api.getOrganizationLeaveRequests(source.organizationId, page, pageSize)
                LeaveSource.AwaitingMe -> api.getPendingLeaveApprovals(page, pageSize)
                is LeaveSource.Mine -> api.getEmployeeLeaveRequests(source.employeeId, page, pageSize)
            }
        result.toLeavePage()
    }

    override suspend fun getLeaveBalances(employeeId: Long, year: Int): ApiResult<List<LeaveBalance>> = safeApiCall {
        api.getLeaveBalanceSummary(employeeId, year).balances.map { it.toDomain() }
    }

    override suspend fun getEmployees(page: Int, pageSize: Int, search: String?, status: EmployeeStatus?): ApiResult<EmployeePage> =
        safeApiCall {
            val result = api.getEmployees(page, pageSize, search?.trim()?.ifEmpty { null }, status?.apiValue)
            EmployeePage(result.content.map { it.toEmployee() }, isLast = result.isLast, totalCount = result.totalElements)
        }

    override suspend fun getEmployee(id: Long): ApiResult<EmployeeDetail> = safeApiCall { api.getEmployee(id).toDetail() }
}

// Lenient like the other mappers: a value the app doesn't recognise is left out rather than failing the screen.

internal fun PeopleDashboardDto.toDomain() = PeopleDashboard(
    date = date.toLocalDateOrNull(),
    workingDay = workingDay,
    scope =
    when (scope) {
        "ORGANIZATION" -> DashboardScope.Organization
        "ASSIGNED_PROJECTS" -> DashboardScope.AssignedProjects
        else -> DashboardScope.None
    },
    headcount = headcount?.takeIf { it.access.isGranted() }?.toDomain(),
    onSite = onSite?.takeIf { it.access.isGranted() }?.toDomain(),
    attendance = attendance?.takeIf { it.access.isGranted() }?.toDomain(),
    pendingLeaveApprovals = pendingLeaveApprovals?.count?.coerceAtLeast(0) ?: 0
)

private fun String?.isGranted() = this == "GRANTED"

private fun HeadcountSectionDto.toDomain() = Headcount(
    total = total.count(),
    active = active.count(),
    probation = probation.count(),
    onLeaveStatus = onLeaveStatus.count(),
    onLeave = onLeave.count(),
    onHalfDayLeave = onHalfDayLeave.count()
)

private fun OnSiteSectionDto.toDomain() =
    OnSite(onSite = onSite.count(), present = present.count(), outsideGeofence = outsideGeofence.count())

/** A granted section without the date's figures says nothing; it is read as no access. */
private fun AttendanceSectionDto.toDomain(): Attendance? {
    val day = today ?: return null
    return Attendance(
        today = day.toDomain(),
        lastWeek = lastWeek?.toDomain(),
        changeVsLastWeek = vsLastWeek?.takeIf { it.isFinite() },
        trend = trend.orEmpty().map { it.toDomain() }
    )
}

private fun AttendanceDayDto.toDomain() = AttendanceDay(
    date = date.toLocalDateOrNull(),
    percent = percent?.takeIf { it.isFinite() }?.coerceIn(0.0, 100.0),
    present = present.coerceAtLeast(0),
    expected = expected.coerceAtLeast(0)
)

private fun Int?.count(): Int = this?.coerceAtLeast(0) ?: 0

internal fun CurrentUserAccessDto.toDomain() = PeopleAccess(
    organizationId = organizationId,
    employeeId = employeeId,
    grants =
    grants.mapValues { (_, scopes) ->
        scopes.mapNotNullTo(mutableSetOf()) { scope ->
            when (scope) {
                "ALL" -> AccessScope.All
                "ASSIGNED_PROJECTS" -> AccessScope.AssignedProjects
                "RELATED" -> AccessScope.Related
                "OWN" -> AccessScope.Own
                else -> null
            }
        }
    }
)

private fun PageDto<LeaveRequestDto>.toLeavePage() =
    LeaveRequestPage(content.map { it.toDomain() }, isLast = isLast, totalCount = maxOf(totalElements, content.size.toLong()))

internal fun LeaveRequestDto.toDomain() = LeaveRequest(
    id = id,
    employeeName = employeeName.orBlankNull() ?: requestNumber.orBlankNull() ?: "#$id",
    leaveType = leavePolicy?.leaveTypeName.orBlankNull() ?: leavePolicy?.leaveTypeCode.orBlankNull(),
    startDate = startDate.toLocalDateOrNull(),
    endDate = endDate.toLocalDateOrNull(),
    startHalf = startHalfDayType.isHalfDay(),
    endHalf = endHalfDayType.isHalfDay(),
    totalDays = totalDays?.takeIf { it.isFinite() && it >= 0 },
    status = LeaveStatus.entries.firstOrNull { it.apiValue == status },
    approverName = currentApproverName.orBlankNull()
)

private fun String?.isHalfDay() = this == "FIRST_HALF" || this == "SECOND_HALF"

internal fun LeaveBalanceDto.toDomain(): LeaveBalance {
    val policy = leavePolicy
    return LeaveBalance(
        leaveType = policy?.leaveTypeName.orBlankNull() ?: policy?.leaveTypeCode.orBlankNull() ?: "#${policy?.id ?: id}",
        code = policy?.leaveTypeCode.orBlankNull(),
        used = used.days(),
        pending = pending.days(),
        // As the web app counts it: the year's quota and what was carried into it.
        entitled = policy?.annualQuota.days() + carryForwardFromPrevious.days()
    )
}

private fun Double?.days(): Double = this?.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0

internal fun EmployeeDto.toEmployee() = Employee(
    id = id,
    name = employeeName.orBlankNull() ?: emailAddress.orBlankNull() ?: "#$id",
    code = employeeId.orBlankNull(),
    designation = designation.orBlankNull(),
    department = department.orBlankNull(),
    status = EmployeeStatus.entries.firstOrNull { it.apiValue.equals(status, ignoreCase = true) },
    photoUrl = profilePictureUrl.orBlankNull()
)

internal fun EmployeeDto.toDetail() = EmployeeDetail(
    employee = toEmployee(),
    email = emailAddress.orBlankNull(),
    phone = phoneNumber.orBlankNull(),
    joiningDate = joiningDate.toLocalDateOrNull(),
    managerId = managerId,
    managerName = managerName.orBlankNull(),
    gender = gender.orBlankNull(),
    bloodGroup = bloodGroup.orBlankNull(),
    qualification = qualification.orBlankNull(),
    experienceYears = experience?.takeIf { it >= 0 },
    skills = skills.orEmpty().mapNotNull { it.orBlankNull() }
)

private fun String?.orBlankNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

/** The backend sends dates as `2026-12-23`, and some as date-times (`2026-01-15T00:00:00`); either gives the day. */
private fun String?.toLocalDateOrNull(): LocalDate? {
    val text = orBlankNull() ?: return null
    return try {
        if ('T' in text) LocalDateTime.parse(text).toLocalDate() else LocalDate.parse(text)
    } catch (e: DateTimeParseException) {
        null
    }
}

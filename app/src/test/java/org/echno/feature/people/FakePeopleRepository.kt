package org.echno.feature.people

import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.feature.people.data.PeopleRepository
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.Employee
import org.echno.feature.people.domain.EmployeeDetail
import org.echno.feature.people.domain.EmployeePage
import org.echno.feature.people.domain.EmployeeStatus
import org.echno.feature.people.domain.LeaveBalance
import org.echno.feature.people.domain.LeaveRequest
import org.echno.feature.people.domain.LeaveRequestPage
import org.echno.feature.people.domain.LeaveSource
import org.echno.feature.people.domain.PeopleAccess
import org.echno.feature.people.domain.PeopleDashboard

/** Answers with whatever the test set, and records what was asked. */
class FakePeopleRepository : PeopleRepository {
    var dashboard: ApiResult<PeopleDashboard> = ApiResult.Failure(AppError.Network)
    var access: ApiResult<PeopleAccess> = ApiResult.Success(employeeAccess)
    val leave = mutableMapOf<LeaveSource, ApiResult<LeaveRequestPage>>()
    var balances: ApiResult<List<LeaveBalance>> = ApiResult.Success(emptyList())

    /** Pages of employees by page number; a page not set fails. */
    val employeePages = mutableMapOf<Int, ApiResult<EmployeePage>>()
    var employee: ApiResult<EmployeeDetail> = ApiResult.Failure(AppError.Network)

    var dashboardRequests = 0
    val leaveRequests = mutableListOf<Pair<LeaveSource, Int>>()
    val balanceRequests = mutableListOf<Pair<Long, Int>>()
    val employeeRequests = mutableListOf<EmployeeQuery>()

    override suspend fun getDashboard(): ApiResult<PeopleDashboard> {
        dashboardRequests++
        return dashboard
    }

    override suspend fun getAccess(): ApiResult<PeopleAccess> = access

    override suspend fun getLeaveRequests(source: LeaveSource, page: Int, pageSize: Int): ApiResult<LeaveRequestPage> {
        leaveRequests += source to page
        return leave[source] ?: ApiResult.Success(LeaveRequestPage(emptyList(), isLast = true, totalCount = 0))
    }

    override suspend fun getLeaveBalances(employeeId: Long, year: Int): ApiResult<List<LeaveBalance>> {
        balanceRequests += employeeId to year
        return balances
    }

    override suspend fun getEmployees(page: Int, pageSize: Int, search: String?, status: EmployeeStatus?): ApiResult<EmployeePage> {
        employeeRequests += EmployeeQuery(page, search, status)
        return employeePages[page] ?: ApiResult.Failure(AppError.Network)
    }

    override suspend fun getEmployee(id: Long): ApiResult<EmployeeDetail> = employee

    data class EmployeeQuery(val page: Int, val search: String?, val status: EmployeeStatus?)
}

/** A plain employee: no permission across the organization. */
val employeeAccess = PeopleAccess(organizationId = 5, employeeId = 42, grants = mapOf("leave:read" to setOf(AccessScope.Own)))

/** An HR admin: invites, and reads everyone's leave. */
val adminAccess =
    PeopleAccess(
        organizationId = 5,
        employeeId = 1,
        grants = mapOf(PeopleAccess.TEAM_INVITE to setOf(AccessScope.All), PeopleAccess.LEAVE_READ to setOf(AccessScope.All))
    )

fun leaveRequest(id: Long, name: String = "Person $id") = LeaveRequest(
    id = id,
    employeeName = name,
    leaveType = "Annual Leave",
    startDate = null,
    endDate = null,
    startHalf = false,
    endHalf = false,
    totalDays = 1.0,
    status = null,
    approverName = null
)

fun leavePage(vararg ids: Long, isLast: Boolean = true) =
    ApiResult.Success(LeaveRequestPage(ids.map { leaveRequest(it) }, isLast = isLast, totalCount = ids.size.toLong()))

fun employee(id: Long) =
    Employee(id, "Employee $id", code = null, designation = null, department = null, status = EmployeeStatus.Active, photoUrl = null)

fun employeePage(vararg ids: Long, isLast: Boolean = true, total: Long = ids.size.toLong()) =
    ApiResult.Success(EmployeePage(ids.map { employee(it) }, isLast = isLast, totalCount = total))

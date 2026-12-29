package org.echno.feature.people

import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.network.NetworkJson
import org.echno.feature.people.data.DefaultPeopleRepository
import org.echno.feature.people.data.PeopleApi
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.Attendance
import org.echno.feature.people.domain.AttendanceDay
import org.echno.feature.people.domain.DashboardScope
import org.echno.feature.people.domain.Employee
import org.echno.feature.people.domain.EmployeeStatus
import org.echno.feature.people.domain.Headcount
import org.echno.feature.people.domain.LeaveBalance
import org.echno.feature.people.domain.LeaveRequest
import org.echno.feature.people.domain.LeaveSource
import org.echno.feature.people.domain.LeaveStatus
import org.echno.feature.people.domain.OnSite
import org.echno.feature.people.domain.PeopleAccess
import org.echno.feature.people.domain.PeopleDashboard
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

class DefaultPeopleRepositoryTest {
    private val server = MockWebServer()
    private lateinit var repository: DefaultPeopleRepository

    @Before
    fun setUp() {
        server.start()
        val api =
            Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(NetworkJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create<PeopleApi>()
        repository = DefaultPeopleRepository(api)
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `reads every section of the dashboard`() = runTest {
        server.enqueue(
            json(
                """{"date":"2026-12-23","workingDay":true,"scope":"ORGANIZATION",
                |"headcount":{"access":"GRANTED","total":120,"active":104,"probation":12,"onLeaveStatus":4,"onLeave":7,"onHalfDayLeave":2},
                |"onSite":{"access":"GRANTED","onSite":86,"present":95,"outsideGeofence":3},
                |"attendance":{"access":"GRANTED","today":{"date":"2026-12-23","percent":84.2,"present":96,"expected":114},
                |"lastWeek":{"date":"2026-12-16","percent":81.8,"present":90,"expected":110},"vsLastWeek":2.4,
                |"trend":[{"date":"2026-12-22","percent":null,"present":0,"expected":0},
                |{"date":"2026-12-23","percent":84.2,"present":96,"expected":114}]},
                |"pendingLeaveApprovals":{"access":"GRANTED","count":3}}
                """.trimMargin()
            )
        )

        val dashboard = (repository.getDashboard() as ApiResult.Success).data

        assertEquals("/api/v1/people/dashboard", server.takeRequest().target)
        val today = LocalDate.of(2026, 12, 23)
        assertEquals(
            PeopleDashboard(
                date = today,
                workingDay = true,
                scope = DashboardScope.Organization,
                headcount = Headcount(total = 120, active = 104, probation = 12, onLeaveStatus = 4, onLeave = 7, onHalfDayLeave = 2),
                onSite = OnSite(onSite = 86, present = 95, outsideGeofence = 3),
                attendance =
                Attendance(
                    today = AttendanceDay(today, 84.2, present = 96, expected = 114),
                    lastWeek = AttendanceDay(today.minusDays(7), 81.8, present = 90, expected = 110),
                    changeVsLastWeek = 2.4,
                    trend = listOf(AttendanceDay(today.minusDays(1), null, 0, 0), AttendanceDay(today, 84.2, 96, 114))
                ),
                pendingLeaveApprovals = 3
            ),
            dashboard
        )
        assertEquals(18, dashboard.attendance?.today?.notCheckedIn)
    }

    @Test
    fun `a denied section is no section`() = runTest {
        server.enqueue(
            json(
                """{"date":"2026-12-23","workingDay":false,"scope":"ASSIGNED_PROJECTS","headcount":{"access":"DENIED"},
                |"onSite":{"access":"GRANTED","onSite":10,"present":12,"outsideGeofence":0},
                |"attendance":{"access":"DENIED"},"pendingLeaveApprovals":{"access":"GRANTED","count":0}}
                """.trimMargin()
            )
        )

        val dashboard = (repository.getDashboard() as ApiResult.Success).data

        assertEquals(DashboardScope.AssignedProjects, dashboard.scope)
        assertFalse(dashboard.workingDay)
        assertNull(dashboard.headcount)
        assertNull(dashboard.attendance)
        assertEquals(OnSite(10, 12, 0), dashboard.onSite)
    }

    @Test
    fun `reads the user's record and the scopes of each permission`() = runTest {
        server.enqueue(
            json(
                """{"organizationId":5,"employeeId":42,"grants":{"team:invite":["ALL"],"leave:read":["OWN","RELATED","SOMETHING_NEW"]},
                |"projectGrants":{"7":{"leave:read":["ALL"]}}}
                """.trimMargin()
            )
        )

        val access = (repository.getAccess() as ApiResult.Success).data

        assertEquals("/api/v1/access/web/current-user-access", server.takeRequest().target)
        assertEquals(
            PeopleAccess(
                organizationId = 5,
                employeeId = 42,
                grants = mapOf("team:invite" to setOf(AccessScope.All), "leave:read" to setOf(AccessScope.Own, AccessScope.Related))
            ),
            access
        )
        assertTrue(access.canInvite)
        // Reading leave on one project, or one's own, isn't reading everyone's.
        assertFalse(access.canReadAllLeave)
    }

    @Test
    fun `each leave source asks its own endpoint`() = runTest {
        repeat(3) { server.enqueue(json("""{"content":[],"totalElements":0,"last":true}""")) }

        repository.getLeaveRequests(LeaveSource.Organization(5), page = 0, pageSize = 3)
        repository.getLeaveRequests(LeaveSource.AwaitingMe, page = 1, pageSize = 20)
        repository.getLeaveRequests(LeaveSource.Mine(42), page = 0, pageSize = 20)

        assertEquals("/api/v1/leave-requests/organization-id/5?pageNo=0&pageSize=3", server.takeRequest().target)
        assertEquals("/api/v1/leave-requests/pending-approvals?pageNo=1&pageSize=20", server.takeRequest().target)
        assertEquals("/api/v1/leave-requests/employee-id/42?pageNo=0&pageSize=20", server.takeRequest().target)
    }

    @Test
    fun `reads leave requests leniently`() = runTest {
        server.enqueue(
            json(
                """{"content":[{"id":1,"employeeName":"Rakesh Kumar",
                |"leavePolicy":{"id":3,"leaveTypeCode":"AL","leaveTypeName":"Annual Leave"},
                |"startDate":"2026-10-16","endDate":"2026-10-18","startHalfDayType":"FULL_DAY","endHalfDayType":"FIRST_HALF",
                |"totalDays":2.5,"status":"PENDING_APPROVAL","currentApproverName":"Asha Menon"},
                |{"id":2,"employeeName":" ","requestNumber":"LR-2","leavePolicy":{"leaveTypeCode":"SL"},"startDate":"bad",
                |"status":"SOMETHING_NEW","totalDays":-1}],
                |"totalElements":2,"last":false}
                """.trimMargin()
            )
        )

        val page = (repository.getLeaveRequests(LeaveSource.AwaitingMe, 0, 20) as ApiResult.Success).data

        assertFalse(page.isLast)
        assertEquals(
            listOf(
                LeaveRequest(
                    id = 1,
                    employeeName = "Rakesh Kumar",
                    leaveType = "Annual Leave",
                    startDate = LocalDate.of(2026, 10, 16),
                    endDate = LocalDate.of(2026, 10, 18),
                    startHalf = false,
                    endHalf = true,
                    totalDays = 2.5,
                    status = LeaveStatus.Pending,
                    approverName = "Asha Menon"
                ),
                LeaveRequest(2, "LR-2", "SL", null, null, false, false, totalDays = null, status = null, approverName = null)
            ),
            page.requests
        )
    }

    @Test
    fun `a balance counts the year's quota and what was carried over`() = runTest {
        server.enqueue(
            json(
                """{"year":2026,"balances":[
                |{"id":1,"leavePolicy":{"id":3,"leaveTypeCode":"AL","leaveTypeName":"Annual Leave","annualQuota":20},
                |"used":18,"pending":1,"available":5,"carryForwardFromPrevious":4},
                |{"id":2,"leavePolicy":{"id":4,"leaveTypeCode":"SL","leaveTypeName":"Sick Leave","annualQuota":12},"used":6.5}]}
                """.trimMargin()
            )
        )

        val balances = (repository.getLeaveBalances(employeeId = 42, year = 2026) as ApiResult.Success).data

        assertEquals("/api/v1/leave-balances/employee/42/summary?year=2026", server.takeRequest().target)
        assertEquals(
            listOf(
                LeaveBalance("Annual Leave", "AL", used = 18.0, pending = 1.0, entitled = 24.0),
                LeaveBalance("Sick Leave", "SL", used = 6.5, pending = 0.0, entitled = 12.0)
            ),
            balances
        )
        assertEquals(75, balances.first().usedPercent)
    }

    @Test
    fun `searches employees by name and status, leaving a blank search out`() = runTest {
        server.enqueue(
            json(
                """{"content":[{"id":7,"employeeId":"EMP-007","employeeName":"Arjun Joseph","designation":"Site Engineer",
                |"department":" ","status":"onLeave"},{"id":8,"emailAddress":"anil@example.com","status":"retired"}],
                |"totalElements":41,"last":false}
                """.trimMargin()
            )
        )
        server.enqueue(json("""{"content":[],"totalElements":0,"last":true}"""))

        val result = repository.getEmployees(page = 0, pageSize = 30, search = " Arjun ", status = EmployeeStatus.OnLeave)
        val page = (result as ApiResult.Success).data
        repository.getEmployees(page = 1, pageSize = 30, search = "  ", status = null)

        assertEquals("/api/v1/employee/web/paginated?pageNo=0&pageSize=30&search=Arjun&status=onLeave", server.takeRequest().target)
        assertEquals("/api/v1/employee/web/paginated?pageNo=1&pageSize=30", server.takeRequest().target)
        assertEquals(41L, page.totalCount)
        assertEquals(
            listOf(
                Employee(7, "Arjun Joseph", "EMP-007", "Site Engineer", null, EmployeeStatus.OnLeave, photoUrl = null),
                Employee(8, "anil@example.com", null, null, null, status = null, photoUrl = null)
            ),
            page.employees
        )
    }

    @Test
    fun `reads one employee, their joining date as a day`() = runTest {
        server.enqueue(
            json(
                """{"id":7,"employeeName":"Arjun Joseph","joiningDate":"2024-06-03T00:00:00","managerId":3,"managerName":"Asha Menon",
                |"phoneNumber":"9847012345","skills":["AutoCAD"," "],"experience":-2}
                """.trimMargin()
            )
        )

        val detail = (repository.getEmployee(7) as ApiResult.Success).data

        assertEquals("/api/v1/employee/7", server.takeRequest().target)
        assertEquals(LocalDate.of(2024, 6, 3), detail.joiningDate)
        assertEquals("Asha Menon", detail.managerName)
        assertEquals(listOf("AutoCAD"), detail.skills)
        assertNull(detail.experienceYears)
    }

    @Test
    fun `a refusal is a typed failure`() = runTest {
        server.enqueue(MockResponse.Builder().code(403).build())

        assertTrue((repository.getEmployees(0, 30, null, null) as ApiResult.Failure).error is AppError.Forbidden)
    }

    private fun json(body: String) = MockResponse.Builder().addHeader("Content-Type", "application/json").body(body).build()
}

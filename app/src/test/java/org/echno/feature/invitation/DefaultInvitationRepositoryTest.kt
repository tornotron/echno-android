package org.echno.feature.invitation

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.network.NetworkJson
import org.echno.feature.invitation.data.DefaultInvitationRepository
import org.echno.feature.invitation.data.InvitationApi
import org.echno.feature.invitation.domain.Invitation
import org.echno.feature.invitation.domain.InvitationStatus
import org.echno.feature.invitation.domain.NewInvitation
import org.echno.feature.invitation.domain.Shift
import org.echno.feature.people.domain.EmployeeStatus
import org.echno.feature.roles.domain.AssignableRole
import org.echno.feature.roles.domain.HeldRole
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

class DefaultInvitationRepositoryTest {
    private val server = MockWebServer()
    private lateinit var repository: DefaultInvitationRepository

    private val ravi =
        NewInvitation(
            email = "ravi@example.com",
            designation = "Site Engineer",
            department = "construction",
            managerId = 5,
            joiningDate = LocalDate.of(2027, 1, 15),
            employeeCode = "EMP-042",
            shiftId = 3,
            status = EmployeeStatus.Probation,
            salary = 65000.0,
            roles = listOf(HeldRole("role-a", null), HeldRole("role-b", 9))
        )

    @Before
    fun setUp() {
        server.start()
        val api =
            Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(NetworkJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create<InvitationApi>()
        repository = DefaultInvitationRepository(api)
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `invites someone with their job and roles`() = runTest {
        server.enqueue(json("""{"id":"i-1","email":"ravi@example.com","status":"PENDING"}""", code = 201))

        val result = repository.invite(ravi)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/invitations/web", request.target)
        assertEquals(
            Json.parseToJsonElement(
                """{"email":"ravi@example.com","roles":[{"roleId":"role-a"},{"roleId":"role-b","projectId":9}],
                |"employee":{"designation":"Site Engineer","department":"construction","joiningDate":"2027-01-15T00:00:00",
                |"employeeId":"EMP-042","salary":65000.0,"managerId":5,"shiftTimingId":3,"status":"probation"}}
                """.trimMargin()
            ),
            Json.parseToJsonElement(request.body?.utf8().orEmpty())
        )
        assertEquals("i-1", (result as ApiResult.Success).data.id)
    }

    @Test
    fun `leaves out what wasn't filled in, but always sends roles`() = runTest {
        server.enqueue(json("""{"id":"i-1"}""", code = 201))

        repository.invite(ravi.copy(managerId = null, employeeCode = null, shiftId = null, salary = null, roles = emptyList()))

        assertEquals(
            Json.parseToJsonElement(
                """{"email":"ravi@example.com","roles":[],"employee":{"designation":"Site Engineer","department":"construction",
                |"joiningDate":"2027-01-15T00:00:00","status":"probation"}}
                """.trimMargin()
            ),
            Json.parseToJsonElement(server.takeRequest().body?.utf8().orEmpty())
        )
    }

    @Test
    fun `an address already invited is a conflict in the backend's words`() = runTest {
        server.enqueue(json("""{"detail":"This address already has an open invitation to the organization"}""", code = 409))

        val error = (repository.invite(ravi) as ApiResult.Failure).error

        assertEquals("This address already has an open invitation to the organization", (error as AppError.Conflict).detail)
    }

    @Test
    fun `reads a page of invitations`() = runTest {
        server.enqueue(
            json(
                """[{"id":"i-1","email":"ravi@example.com","status":"ACCEPTED","expiresAt":"2027-01-05T09:00:00Z",
                |"sentAt":"2026-12-29T09:00:00Z","acceptedAt":"2026-12-30T09:00:00Z","roles":[],
                |"employee":{"designation":"Site Engineer","department":"construction","status":"active"},"emailDelivery":"SENT"},
                |{"id":"i-2","email":"x@example.com","status":"SOMETHING_NEW","expiresAt":"soon","emailDelivery":"FAILED"}]
                """.trimMargin()
            )
        )

        val page = (repository.getInvitations(page = 1, pageSize = 2) as ApiResult.Success).data

        assertEquals("/api/v1/invitations/web?pageNo=1&pageSize=2", server.takeRequest().target)
        assertFalse(page.isLast)
        assertEquals(
            listOf(
                Invitation(
                    id = "i-1",
                    email = "ravi@example.com",
                    status = InvitationStatus.Accepted,
                    designation = "Site Engineer",
                    department = "construction",
                    expiresAt = Instant.parse("2027-01-05T09:00:00Z"),
                    sentAt = Instant.parse("2026-12-29T09:00:00Z"),
                    acceptedAt = Instant.parse("2026-12-30T09:00:00Z"),
                    emailFailed = false
                ),
                Invitation("i-2", "x@example.com", null, null, null, null, null, null, emailFailed = true)
            ),
            page.invitations
        )
    }

    @Test
    fun `a page that isn't full is the last`() = runTest {
        server.enqueue(json("""[{"id":"i-1"}]"""))

        assertTrue((repository.getInvitations(page = 0, pageSize = 2) as ApiResult.Success).data.isLast)
    }

    @Test
    fun `sends again and revokes by id`() = runTest {
        server.enqueue(json("""{"id":"i-1","status":"PENDING"}"""))
        server.enqueue(json("""{"id":"i-1","status":"REVOKED"}"""))

        repository.resend("i-1")
        val revoked = repository.revoke("i-1")

        assertEquals("/api/v1/invitations/web/i-1/resend", server.takeRequest().target)
        assertEquals("/api/v1/invitations/web/i-1/revoke", server.takeRequest().target)
        assertEquals(InvitationStatus.Revoked, (revoked as ApiResult.Success).data.status)
    }

    @Test
    fun `reads every page of the roles the user may give`() = runTest {
        server.enqueue(
            json(
                """{"content":[{"id":"role-a","name":"Clerk","slug":"clerk","subtitle":null,"description":"Keeps the books",
                |"organizationWideOnly":true}],"page":0,"size":100,"totalElements":2,"totalPages":2}
                """.trimMargin()
            )
        )
        server.enqueue(
            json(
                """{"content":[{"id":"role-b","name":"Site Engineer","slug":"site-engineer","organizationWideOnly":false}],
                |"page":1,"size":100,"totalElements":2,"totalPages":2}
                """.trimMargin()
            )
        )

        val roles = (repository.getAssignableRoles() as ApiResult.Success).data

        assertEquals("/api/v1/invitations/web/assignable-roles?pageNo=0&pageSize=100", server.takeRequest().target)
        assertEquals("/api/v1/invitations/web/assignable-roles?pageNo=1&pageSize=100", server.takeRequest().target)
        assertEquals(
            listOf(
                AssignableRole("role-a", "Clerk", "Keeps the books", organizationWideOnly = true),
                AssignableRole("role-b", "Site Engineer", null, organizationWideOnly = false)
            ),
            roles
        )
    }

    @Test
    fun `reads the shifts by name`() = runTest {
        server.enqueue(
            json("""[{"id":2,"shiftName":"Night"},{"id":1,"shiftName":"General","startTime":"09:00:00","endTime":"18:00:00"}]""")
        )

        val shifts = (repository.getShifts() as ApiResult.Success).data

        assertEquals("/api/v1/shift-timings", server.takeRequest().target)
        assertEquals(listOf(Shift(1, "General", LocalTime.of(9, 0), LocalTime.of(18, 0)), Shift(2, "Night", null, null)), shifts)
    }

    private fun json(body: String, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()
}

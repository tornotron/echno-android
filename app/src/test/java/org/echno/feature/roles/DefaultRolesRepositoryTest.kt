package org.echno.feature.roles

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.network.NetworkJson
import org.echno.feature.people.domain.AccessScope
import org.echno.feature.roles.data.DefaultRolesRepository
import org.echno.feature.roles.data.RolesApi
import org.echno.feature.roles.domain.HeldRole
import org.echno.feature.roles.domain.PermissionArea
import org.echno.feature.roles.domain.PermissionSection
import org.echno.feature.roles.domain.RoleAssignment
import org.echno.feature.roles.domain.RoleDetails
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

class DefaultRolesRepositoryTest {
    private val server = MockWebServer()
    private lateinit var repository: DefaultRolesRepository

    @Before
    fun setUp() {
        server.start()
        val api =
            Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(NetworkJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create<RolesApi>()
        repository = DefaultRolesRepository(api)
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `offers only checked actions, in the backend's order of sections`() = runTest {
        server.enqueue(
            json(
                """{"sections":["Projects","Money"],"areas":[
                |{"id":"finance","label":"Finance","section":"Money","scopeAware":false,
                |"actions":[{"action":"read","enforced":true},{"action":"delete","enforced":false}]},
                |{"id":"wbs","label":"Work Breakdown","section":"Projects","scopeAware":true,"actions":[{"action":"read","enforced":true}]},
                |{"id":"leave","label":"Leave","section":"Projects","scopeAware":true,"actions":[{"action":"read","enforced":true}]},
                |{"id":"idle","label":"Idle","section":"Money","actions":[{"action":"read","enforced":false}]}]}
                """.trimMargin()
            )
        )

        val sections = (repository.getPermissionSections() as ApiResult.Success).data

        assertEquals("/api/v1/access/web/catalog", server.takeRequest().target)
        assertEquals(
            listOf(
                PermissionSection(
                    "Projects",
                    listOf(
                        PermissionArea("wbs", "Work Breakdown", setOf("read"), listOf(AccessScope.All, AccessScope.AssignedProjects)),
                        PermissionArea("leave", "Leave", setOf("read"), AccessScope.entries)
                    )
                ),
                PermissionSection("Money", listOf(PermissionArea("finance", "Finance", setOf("read"), listOf(AccessScope.All))))
            ),
            sections
        )
    }

    @Test
    fun `an area told apart only by project offers all or the assigned projects`() = runTest {
        val ids = listOf("documents", "client-remarks", "payment-reversals", "progress-bills")
        val areas =
            ids.joinToString(",") {
                """{"id":"$it","label":"$it","section":"Money","scopeAware":true,"actions":[{"action":"read","enforced":true}]}"""
            }
        server.enqueue(json("""{"sections":["Money"],"areas":[$areas]}"""))

        val offered = (repository.getPermissionSections() as ApiResult.Success).data.single().areas

        assertEquals(ids, offered.map { it.id })
        offered.forEach { assertEquals(it.id, listOf(AccessScope.All, AccessScope.AssignedProjects), it.scopes) }
    }

    @Test
    fun `reads a role and notices a permission it can't read`() = runTest {
        server.enqueue(
            json(
                """{"id":"r1","slug":"clerk","name":"Clerk","description":"","organizationWideOnly":true,
                |"grants":[{"permission":"finance:read","scope":"ALL"},{"permission":"wbs:read","scope":"TEAM"}],
                |"assignments":[{"employeeId":7,"projectId":3},{"employeeId":7,"projectId":4}],"grantableRoleIds":["r2"]}
                """.trimMargin()
            )
        )

        val role = (repository.getRole("r1") as ApiResult.Success).data

        assertEquals("/api/v1/access/web/roles/r1", server.takeRequest().target)
        assertEquals(RoleDetails("Clerk", null, null), role.details)
        assertEquals(setOf(grant("finance:read")), role.grants)
        assertTrue(role.hasUnreadableGrants)
        assertTrue(role.organizationWideOnly)
        assertEquals(listOf(RoleAssignment(7, 3), RoleAssignment(7, 4)), role.assignments)
        assertEquals(1, role.holderCount)
        assertEquals(setOf("r2"), role.grantableRoleIds)
    }

    @Test
    fun `sends permissions without the view they bring`() = runTest {
        server.enqueue(MockResponse(code = 204))

        val result =
            repository.replaceGrants(
                "r1",
                linkedSetOf(grant("wbs:read", AccessScope.AssignedProjects), grant("wbs:edit", AccessScope.AssignedProjects))
            )

        assertEquals(ApiResult.Success(Unit), result)
        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/api/v1/access/web/roles/r1/grants", request.target)
        assertEquals("""{"grants":[{"permission":"wbs:edit","scope":"ASSIGNED_PROJECTS"}]}""", request.body?.utf8())
    }

    @Test
    fun `replaces a person's roles`() = runTest {
        server.enqueue(MockResponse(code = 204))

        assertEquals(ApiResult.Success(Unit), repository.replaceUserRoles(7, listOf(HeldRole("r1", 3))))

        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/api/v1/access/web/users/7/roles", request.target)
        assertEquals("""{"roles":[{"roleId":"r1","projectId":3}]}""", request.body?.utf8())
    }

    @Test
    fun `a taken name is a conflict`() = runTest {
        server.enqueue(json("""{"detail":"A role with this name already exists"}""", code = 409))

        val result = repository.createRole(RoleDetails("Clerk", null, null)) as ApiResult.Failure

        assertTrue(result.error is AppError.Conflict)
    }

    private fun json(body: String, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()
}

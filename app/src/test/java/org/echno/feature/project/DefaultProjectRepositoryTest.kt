package org.echno.feature.project

import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.network.NetworkJson
import org.echno.feature.project.data.DefaultProjectRepository
import org.echno.feature.project.data.ProjectApi
import org.echno.feature.project.domain.Project
import org.echno.feature.project.domain.ProjectAttachment
import org.echno.feature.project.domain.ProjectDetail
import org.echno.feature.project.domain.ProjectStatus
import org.echno.feature.project.domain.ProjectTask
import org.echno.feature.project.domain.ProjectType
import org.echno.feature.project.domain.TaskStatus
import org.echno.feature.project.domain.TeamMember
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

class DefaultProjectRepositoryTest {
    private val server = MockWebServer()
    private lateinit var repository: DefaultProjectRepository

    @Before
    fun setUp() {
        server.start()
        val api =
            Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(NetworkJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create<ProjectApi>()
        repository = DefaultProjectRepository(api)
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `reads a page of projects, skipping the team, tasks and attachments`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .body(
                    """{"content":[{"id":42,"projectName":"Tower B, Riverside Residences","status":"onHold",
                    |"projectType":"MIXED_USE","projectCity":"Chennai","projectState":"Tamil Nadu","progress":34.6,
                    |"startDate":"2026-09-01T00:00:00","endDate":"2027-06-30T00:00:00","projectAddress":12,
                    |"employees":[{"id":7}],"tasks":[],"attachments":[]}],
                    |"pageable":{"pageNumber":1,"pageSize":20},"totalElements":21,"totalPages":2,"number":1,"size":20,
                    |"first":false,"last":true,"numberOfElements":1,"empty":false}
                    """.trimMargin()
                )
                .build()
        )

        val page = (repository.getProjects(page = 1, pageSize = 20) as ApiResult.Success).data

        assertEquals("/api/v1/project?pageNo=1&pageSize=20", server.takeRequest().target)
        assertTrue(page.isLast)
        assertEquals(21L, page.totalCount)
        assertEquals(
            listOf(
                Project(
                    id = 42,
                    name = "Tower B, Riverside Residences",
                    status = ProjectStatus.OnHold,
                    type = ProjectType.MixedUse,
                    city = "Chennai",
                    state = "Tamil Nadu",
                    progress = 35,
                    startDate = LocalDate.of(2026, 9, 1),
                    endDate = LocalDate.of(2027, 6, 30)
                )
            ),
            page.projects
        )
    }

    @Test
    fun `missing or unknown details stay empty, and the name falls back to the id`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .body(
                    """{"content":[{"id":7,"projectName":" ","status":"paused","projectType":"MARINE","projectCity":"",
                    |"progress":140.0,"startDate":"soon"}],"last":false}
                    """.trimMargin()
                )
                .build()
        )

        val page = (repository.getProjects(page = 0, pageSize = 20) as ApiResult.Success).data

        assertFalse(page.isLast)
        assertEquals(
            Project(7, "#7", status = null, type = null, city = null, state = null, progress = 100, startDate = null, endDate = null),
            page.projects.single()
        )
    }

    @Test
    fun `reads one project with its team, tasks and attachments`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .body(
                    """{"id":42,"projectName":"Tower B","description":"Twelve storeys.","status":"completed",
                    |"projectType":"RESIDENTIAL","projectAddress":"12 Marina Road","projectCity":"Chennai",
                    |"projectState":"Tamil Nadu","projectPostalCode":"600004","progress":80.4,
                    |"startDate":"2026-09-01T00:00:00","endDate":null,"completedManually":true,
                    |"createdAt":"2026-08-01T09:00:00","updatedAt":"2026-08-28T16:41:12","customerId":"6b1e9c22",
                    |"projectLatitude":13.08,"employees":[{"id":7,"employeeName":"Ravi Kumar","designation":"Site Engineer",
                    |"phoneNumber":"9847012345","shiftTiming":{"id":5},"orgRoles":["project-manager"]}],
                    |"tasks":[{"id":108,"title":"Pour slab","status":"onGoing","progress":49.5,"startDate":"2026-09-05T08:00:00",
                    |"endDate":"2026-09-07T17:00:00","assignees":[{"id":7}],"issues":[]}],
                    |"attachments":[{"id":88,"url":"https://files.example/a?sig=x","fileName":"plan.pdf",
                    |"contentType":"application/pdf","fileSize":284410,"issuedOn":"2026-06-10"}]}
                    """.trimMargin()
                )
                .build()
        )

        val detail = (repository.getProject(42) as ApiResult.Success).data

        assertEquals("/api/v1/project/42", server.takeRequest().target)
        assertEquals(
            ProjectDetail(
                project =
                Project(
                    id = 42,
                    name = "Tower B",
                    status = ProjectStatus.Completed,
                    type = ProjectType.Residential,
                    city = "Chennai",
                    state = "Tamil Nadu",
                    progress = 80,
                    startDate = LocalDate.of(2026, 9, 1),
                    endDate = null
                ),
                description = "Twelve storeys.",
                address = "12 Marina Road",
                postalCode = "600004",
                completedManually = true,
                createdOn = LocalDate.of(2026, 8, 1),
                updatedOn = LocalDate.of(2026, 8, 28),
                team = listOf(TeamMember(7, "Ravi Kumar", "Site Engineer", "9847012345")),
                tasks =
                listOf(
                    ProjectTask(108, "Pour slab", TaskStatus.OnGoing, 50, LocalDate.of(2026, 9, 5), LocalDate.of(2026, 9, 7))
                ),
                attachments =
                listOf(ProjectAttachment(88, "plan.pdf", "https://files.example/a?sig=x", "application/pdf", 284410))
            ),
            detail
        )
    }

    @Test
    fun `a project with nothing but its id still reads, with empty lists`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .body("""{"id":9,"employees":null,"tasks":[{"id":3,"title":" ","status":"paused"}],"attachments":[{"id":1}]}""")
                .build()
        )

        val detail = (repository.getProject(9) as ApiResult.Success).data

        assertEquals("#9", detail.project.name)
        assertFalse(detail.completedManually)
        assertEquals(emptyList<TeamMember>(), detail.team)
        assertEquals(listOf(ProjectTask(3, "#3", status = null, progress = null, startDate = null, endDate = null)), detail.tasks)
        assertEquals(listOf(ProjectAttachment(1, fileName = null, url = null, contentType = null, sizeBytes = null)), detail.attachments)
    }

    @Test
    fun `a project that no longer exists is reported as not found`() = runTest {
        server.enqueue(MockResponse.Builder().code(404).build())

        val result = repository.getProject(42)

        assertTrue((result as ApiResult.Failure).error is AppError.NotFound)
    }

    @Test
    fun `a failed request is reported, not thrown`() = runTest {
        server.enqueue(MockResponse.Builder().code(403).build())

        val result = repository.getProjects(page = 0, pageSize = 20)

        assertTrue((result as ApiResult.Failure).error is AppError.Forbidden)
    }
}

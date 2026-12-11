package org.echno.feature.home

import java.time.LocalDateTime
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.network.NetworkJson
import org.echno.feature.home.data.DefaultHomeRepository
import org.echno.feature.home.data.HomeApi
import org.echno.feature.home.domain.IssueCounts
import org.echno.feature.home.domain.PortfolioProject
import org.echno.feature.home.domain.SiteAddress
import org.echno.feature.project.domain.ProjectStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

class DefaultHomeRepositoryTest {
    private val server = MockWebServer()
    private lateinit var repository: DefaultHomeRepository

    @Before
    fun setUp() {
        server.start()
        val api =
            Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(NetworkJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create<HomeApi>()
        repository = DefaultHomeRepository(api)
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `reads the portfolio in one request, its address as the site`() = runTest {
        server.enqueue(
            json(
                """{"content":[{"id":42,"projectName":"Riverside Housing","status":"approved","projectAddress":" 12 Marina Road ",
                |"projectCity":"Kochi","projectState":"Kerala","projectPostalCode":"682001","progress":71.6,"memberCount":64,
                |"taskCount":120,"customerId":null},
                |{"id":43,"projectName":" ","status":"somethingNew","progress":140.0,"memberCount":-1}],
                |"totalElements":2,"totalPages":1,"number":0,"size":500,"first":true,"last":true}
                """.trimMargin()
            )
        )

        val portfolio = (repository.getPortfolio() as ApiResult.Success).data

        assertEquals("/api/v1/project/web/summary?pageNo=0&pageSize=500", server.takeRequest().target)
        assertEquals(2L, portfolio.totalCount)
        assertEquals(
            listOf(
                PortfolioProject(
                    id = 42,
                    name = "Riverside Housing",
                    status = ProjectStatus.Approved,
                    city = "Kochi",
                    state = "Kerala",
                    site = SiteAddress("12 Marina Road", "Kochi", "682001"),
                    progress = 72,
                    memberCount = 64
                ),
                // Unknown or impossible values are left out or kept in range, not a failed dashboard.
                PortfolioProject(43, "#43", status = null, city = null, state = null, site = null, progress = 100, memberCount = null)
            ),
            portfolio.projects
        )
    }

    @Test
    fun `open issues are every status but resolved and closed`() = runTest {
        server.enqueue(json("""{"total":20,"byStatus":{"open":6,"inProgress":4,"blocked":2,"resolved":5,"closed":3}}"""))
        server.enqueue(json("""{"total":0,"byStatus":{}}"""))

        assertEquals(ApiResult.Success(IssueCounts(open = 12, blocked = 2)), repository.getIssueCounts(projectId = null))
        assertEquals("/api/v1/issues/web/stats", server.takeRequest().target)

        assertEquals(ApiResult.Success(IssueCounts(open = 0, blocked = 0)), repository.getIssueCounts(projectId = 7))
        assertEquals("/api/v1/issues/web/stats?projectId=7", server.takeRequest().target)
    }

    @Test
    fun `badge counts come from the user's own queues`() = runTest {
        server.enqueue(json("""{"count":3}"""))
        server.enqueue(json("""{"count":14}"""))
        server.enqueue(json("""{"count":0}"""))

        assertEquals(ApiResult.Success(3L), repository.getUnreadNotificationCount())
        assertEquals("/api/v1/notifications/unread-count", server.takeRequest().target)
        assertEquals(ApiResult.Success(14L), repository.getPendingLeaveApprovalCount())
        assertEquals("/api/v1/leave-requests/pending-approvals/count", server.takeRequest().target)
        assertEquals(ApiResult.Success(0L), repository.getPendingAttendanceApprovalCount())
        assertEquals("/api/v1/attendance/pending-approvals/count", server.takeRequest().target)
    }

    @Test
    fun `expiring documents are counted, not read`() = runTest {
        server.enqueue(json("""[{"id":1,"fileName":"insurance.pdf"},{"id":2}]"""))

        assertEquals(ApiResult.Success(2L), repository.getExpiringAssetDocumentCount(withinDays = 7))
        assertEquals("/api/v1/assets/documents/expiring?withinDays=7", server.takeRequest().target)
    }

    @Test
    fun `GRNs in a range are counted from a page of one`() = runTest {
        server.enqueue(json("""{"content":[{"id":9}],"totalElements":186,"totalPages":186,"number":0,"size":1}"""))

        val count = repository.getGrnCount(LocalDateTime.of(2026, 12, 4, 10, 30, 15, 999), LocalDateTime.of(2026, 12, 11, 10, 30, 15))

        assertEquals(ApiResult.Success(186L), count)
        assertEquals(
            // Retrofit escapes the colons; the backend reads them back as ISO date-times without the nanoseconds.
            "/api/v1/grns/date-range?startDate=2026-12-04T10%3A30%3A15&endDate=2026-12-11T10%3A30%3A15&pageNo=0&pageSize=1",
            server.takeRequest().target
        )
    }

    @Test
    fun `a role without access is told apart from a failure`() = runTest {
        server.enqueue(MockResponse.Builder().code(403).build())

        val result = repository.getGrnCount(LocalDateTime.of(2026, 12, 4, 0, 0), LocalDateTime.of(2026, 12, 11, 0, 0))

        assertTrue((result as ApiResult.Failure).error is AppError.Forbidden)
    }

    private fun json(body: String) = MockResponse.Builder().addHeader("Content-Type", "application/json").body(body).build()
}

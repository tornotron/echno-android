package org.echno.feature.organization

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.echno.core.network.ApiResult
import org.echno.core.network.AppError
import org.echno.core.network.NetworkJson
import org.echno.core.network.OrganizationInterceptor
import org.echno.core.session.SelectedOrganization
import org.echno.feature.organization.data.DefaultOrganizationRepository
import org.echno.feature.organization.data.OrganizationApi
import org.echno.feature.organization.domain.Organization
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

class DefaultOrganizationRepositoryTest {
    private val server = MockWebServer()
    private val selectedOrganization = SelectedOrganization()
    private lateinit var repository: DefaultOrganizationRepository

    @Before
    fun setUp() {
        server.start()
        val api =
            Retrofit.Builder()
                .baseUrl(server.url("/"))
                .client(OkHttpClient.Builder().addInterceptor(OrganizationInterceptor(selectedOrganization)).build())
                .addConverterFactory(NetworkJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create<OrganizationApi>()
        repository = DefaultOrganizationRepository(api)
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `asks for the user, then their organizations, whichever one is selected`() = runTest {
        selectedOrganization.select(5)
        server.enqueue(MockResponse.Builder().body("""{"id":42,"name":"Asha"}""").build())
        server.enqueue(
            MockResponse.Builder()
                .body(
                    """[{"id":12,"organizationName":"Periyar Infra","isActive":false},{"id":5,"organizationName":"Malabar Builders","organizationAddress":"Kozhikode"}]"""
                )
                .build()
        )

        val result = repository.getMyOrganizations(memberOf = listOf(5, 12))

        val user = server.takeRequest()
        // Not "/api/v1/user": only this one turns an accepted invitation into a membership.
        assertEquals("/api/v1/user/web", user.target)
        assertNull(user.headers["X-Organization-Id"])
        val organizations = server.takeRequest()
        assertEquals("/api/v1/user/42/organizations", organizations.target)
        assertNull(organizations.headers["X-Organization-Id"])
        assertEquals(
            listOf(
                Organization(5, "Malabar Builders", "Kozhikode", isActive = true),
                Organization(12, "Periyar Infra", null, isActive = false)
            ),
            (result as ApiResult.Success).data
        )
    }

    @Test
    fun `a backend that wants an organization named is asked again in the first one's name`() = runTest {
        server.enqueue(MockResponse.Builder().body("""{"id":42}""").build())
        server.enqueue(MockResponse.Builder().code(400).body("""{"error":"X-Organization-Id header required"}""").build())
        server.enqueue(MockResponse.Builder().body("""{"id":42}""").build())
        server.enqueue(MockResponse.Builder().body("""[{"id":5},{"id":12}]""").build())

        val result = repository.getMyOrganizations(memberOf = listOf(5, 12))

        repeat(2) { assertNull(server.takeRequest().headers["X-Organization-Id"]) }
        repeat(2) { assertEquals("5", server.takeRequest().headers["X-Organization-Id"]) }
        assertEquals(setOf(5L, 12L), (result as ApiResult.Success).data.map { it.id }.toSet())
    }

    @Test
    fun `a token without memberships still asks the server, without a scope`() = runTest {
        server.enqueue(MockResponse.Builder().body("""{"id":42}""").build())
        server.enqueue(MockResponse.Builder().body("""[{"id":5,"organizationName":"Malabar Builders"}]""").build())

        val result = repository.getMyOrganizations(emptyList())

        assertNull(server.takeRequest().headers["X-Organization-Id"])
        assertNull(server.takeRequest().headers["X-Organization-Id"])
        assertEquals(listOf(5L), (result as ApiResult.Success).data.map { it.id })
    }

    @Test
    fun `an account the backend has no user for is in no organization`() = runTest {
        server.enqueue(MockResponse.Builder().code(404).body("""{"detail":"The signed-in account has no user yet"}""").build())

        assertEquals(ApiResult.Success(emptyList<Organization>()), repository.getMyOrganizations(emptyList()))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `any other failure to find the user is an error`() = runTest {
        server.enqueue(MockResponse.Builder().code(500).build())

        assertTrue((repository.getMyOrganizations(emptyList()) as ApiResult.Failure).error is AppError.Server)
    }
}

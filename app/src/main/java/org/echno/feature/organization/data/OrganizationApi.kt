package org.echno.feature.organization.data

import org.echno.feature.organization.data.dto.CurrentUserDto
import org.echno.feature.organization.data.dto.OrganizationDto
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path

/**
 * These calls run before an organization is chosen, or ask whether the chosen one is still the user's, so
 * they say which one they are for: an id, or [OrganizationInterceptor.NO_ORGANIZATION][org.echno.core.network.OrganizationInterceptor.NO_ORGANIZATION]
 * for none.
 */
interface OrganizationApi {
    /**
     * The first call after sign-in, and what makes an employee of someone who accepted an invitation: the backend
     * links their account here. 404 when the account belongs to nobody yet:
     * no invitation, or none accepted with this email address.
     */
    @GET("api/v1/user/web")
    suspend fun getCurrentUser(@Header("X-Organization-Id") organizationId: String): CurrentUserDto

    @GET("api/v1/user/{userId}/organizations")
    suspend fun getOrganizations(@Path("userId") userId: Long, @Header("X-Organization-Id") organizationId: String): List<OrganizationDto>
}
